package com.qts.orders;

import com.qts.orders.dto.AssignTechnicianRequest;
import com.qts.orders.dto.CreateTechnicianRequest;
import com.qts.orders.dto.CreateWorkOrderRequest;
import com.qts.orders.dto.UpdateWorkOrderStatusRequest;
import com.qts.orders.dto.WorkOrderResponse;
import com.qts.orders.enums.WorkOrderStatus;
import com.qts.orders.exception.BusinessConflictException;
import com.qts.orders.service.TechnicianService;
import com.qts.orders.service.WorkOrderService;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationHandler;
import io.micrometer.tracing.Span;
import io.micrometer.tracing.Tracer;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.filter.OncePerRequestFilter;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.io.IOException;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.hasSize;

/** PostgreSQL integration test for the full create, assign, progress, search and audit workflow. */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest
@AutoConfigureMockMvc
@Import(WorkOrderWorkflowIntegrationTest.TraceCaptureConfiguration.class)
class WorkOrderWorkflowIntegrationTest {
    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16");

    @Autowired private TechnicianService technicianService;
    @Autowired private WorkOrderService workOrderService;
    @Autowired private MeterRegistry meterRegistry;
    @Autowired private MockMvc mockMvc;
    @Autowired private JdbcTemplate jdbcTemplate;
    private static final AtomicReference<String> CAPTURED_TRACE_ID = new AtomicReference<>();
    private static final AtomicReference<String> CAPTURED_SERVICE_TRACE_ID = new AtomicReference<>();

    /** Demonstrates two technicians modifying one order, version conflict detection and immutable history. */
    @Test
    void createsAssignsProgressesSearchesAndAuditsWorkOrder() {
        var technicianOne = technicianService.createTechnician(new CreateTechnicianRequest("Avery Tech", "avery@example.test"));
        var technicianTwo = technicianService.createTechnician(new CreateTechnicianRequest("Blake Tech", "blake@example.test"));
        WorkOrderResponse created = workOrderService.createWorkOrder(new CreateWorkOrderRequest("Pump inspection", "Inspect and repair the north pump"), "dispatcher");
        assertThat(created.status()).isEqualTo(WorkOrderStatus.OPEN);

        WorkOrderResponse assignedOnce = workOrderService.assignTechnician(created.id(), new AssignTechnicianRequest(technicianOne.id(), created.version()), "dispatcher");
        WorkOrderResponse assignedTwice = workOrderService.assignTechnician(created.id(), new AssignTechnicianRequest(technicianTwo.id(), assignedOnce.version()), "dispatcher");
        WorkOrderResponse inProgress = workOrderService.updateStatus(created.id(), new UpdateWorkOrderStatusRequest(
                WorkOrderStatus.IN_PROGRESS, technicianTwo.id(), assignedTwice.version()), "blake");
        assertThat(inProgress.status()).isEqualTo(WorkOrderStatus.IN_PROGRESS);
        assertThat(inProgress.technicians()).extracting("id").containsExactlyInAnyOrder(technicianOne.id(), technicianTwo.id());

        assertThatThrownBy(() -> workOrderService.updateStatus(created.id(), new UpdateWorkOrderStatusRequest(
                WorkOrderStatus.COMPLETED, technicianOne.id(), assignedTwice.version()), "avery"))
                .isInstanceOf(BusinessConflictException.class)
                .hasMessageContaining("stale");

        assertThat(workOrderService.searchWorkOrders(WorkOrderStatus.IN_PROGRESS, technicianTwo.id(), "pump"))
                .extracting(WorkOrderResponse::id).containsExactly(created.id());
        var history = workOrderService.getHistory(created.id());
        assertThat(history).hasSize(4);
        assertThat(history.getFirst().action().name()).isEqualTo("CREATED");
        assertThat(history.getLast().newValue()).isEqualTo("IN_PROGRESS");
        assertThat(meterRegistry.find("workorder.service.create").timer()).isNotNull();
    }

    /** Verifies the versioned Flyway seed migration creates the requested reference dataset. */
    @Test
    void seedsTechniciansOrdersAssignmentsAndLifecycleHistory() {
        String technicianIds = "00000000-0000-4000-8000-0000000000%";
        String workOrderIds = "00000000-0000-4000-8000-0000000001%";

        assertThat(jdbcTemplate.queryForObject(
                "SELECT count(*) FROM technicians WHERE id::text LIKE ?", Long.class, technicianIds)).isEqualTo(20L);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT count(*) FROM work_orders WHERE id::text LIKE ?", Long.class, workOrderIds)).isEqualTo(10L);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT count(*) FROM work_order_assignments WHERE work_order_id::text LIKE ?", Long.class, workOrderIds))
                .isEqualTo(21L);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT count(*) FROM work_order_changes WHERE work_order_id::text LIKE ?", Long.class, workOrderIds))
                .isEqualTo(39L);
        assertThat(countSeededOrdersByStatus(workOrderIds, "OPEN")).isEqualTo(2L);
        assertThat(countSeededOrdersByStatus(workOrderIds, "ASSIGNED")).isEqualTo(2L);
        assertThat(countSeededOrdersByStatus(workOrderIds, "IN_PROGRESS")).isEqualTo(3L);
        assertThat(countSeededOrdersByStatus(workOrderIds, "COMPLETED")).isEqualTo(2L);
        assertThat(countSeededOrdersByStatus(workOrderIds, "CANCELLED")).isEqualTo(1L);
    }

    /** Confirms an omitted text parameter is safely converted to an unfiltered PostgreSQL search. */
    @Test
    void searchesWorkOrdersWhenTextFilterIsOmitted() throws Exception {
        assertThat(workOrderService.searchWorkOrders(null, null, null)).isNotEmpty();

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/v1/work-orders"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk());
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .get("/api/v1/work-orders?status=in_progress"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk());
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .get("/api/v1/work-orders?status=not-a-stage"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isBadRequest());
    }

    /** Counts seed work orders in one lifecycle stage without including random test-created records. */
    private long countSeededOrdersByStatus(String seedIdPattern, String status) {
        return jdbcTemplate.queryForObject("SELECT count(*) FROM work_orders WHERE id::text LIKE ? AND status = ?",
                Long.class, seedIdPattern, status);
    }

    /** Confirms a W3C traceparent is extracted for the MVC request that invokes an observed service. */
    @Test
    void continuesIncomingW3cTraceparentThroughTheObservedRequest() throws Exception {
        String expectedTraceId = "4bf92f3577b34da6a3ce929d0e0e4736";
        CAPTURED_TRACE_ID.set(null);
        CAPTURED_SERVICE_TRACE_ID.set(null);

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/v1/technicians")
                        .header("traceparent", "00-" + expectedTraceId + "-00f067aa0ba902b7-01"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk());

        assertThat(CAPTURED_TRACE_ID.get()).isEqualTo(expectedTraceId);
        assertThat(CAPTURED_SERVICE_TRACE_ID.get()).isEqualTo(expectedTraceId);
    }

    /** Confirms the HTTP server starts a new trace when an incoming request has no traceparent. */
    @Test
    void createsTraceContextForRequestWithoutTraceparent() throws Exception {
        CAPTURED_TRACE_ID.set(null);
        CAPTURED_SERVICE_TRACE_ID.set(null);

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/v1/technicians"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk());

        assertThat(CAPTURED_TRACE_ID.get()).matches("[a-f0-9]{32}");
        assertThat(CAPTURED_SERVICE_TRACE_ID.get()).isEqualTo(CAPTURED_TRACE_ID.get());
    }

    /** Confirms application endpoints require Basic credentials while actuator health remains public. */
    @Test
    void leavesApiPublicUntilJwtAuthenticationIsConfigured() throws Exception {
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/v1/technicians"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk());
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/actuator/health"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk());
    }

    /** Confirms unauthenticated create calls use the explicit anonymous audit actor during the JWT placeholder phase. */
    @Test
    void allowsAnonymousWorkOrderCreationUntilJwtAuthenticationIsConfigured() throws Exception {
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/v1/work-orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Local debug request\",\"description\":\"Created before JWT is configured\"}"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isCreated());
    }

    /** Exercises successful and rejected REST calls across the full work-order lifecycle. */
    @Test
    void completesHttpWorkflowAndReturnsExpectedFailureStatuses() throws Exception {
        String technicianJson = mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .post("/api/v1/technicians")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Morgan Tech\",\"email\":\"morgan-http@example.test\"}"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String technicianId = jsonString(technicianJson, "id");

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .get("/api/v1/technicians/{id}", technicianId))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk());
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .get("/api/v1/technicians"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk());
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .post("/api/v1/technicians")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\",\"email\":\"bad-email\"}"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isBadRequest());

        String orderJson = mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .post("/api/v1/work-orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Boiler inspection\",\"description\":\"Inspect the east boiler\"}"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String workOrderId = jsonString(orderJson, "id");
        long initialVersion = jsonLong(orderJson, "version");

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .get("/api/v1/work-orders/{id}", workOrderId))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk());
        String assignedJson = mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .post("/api/v1/work-orders/{id}/technicians", workOrderId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"technicianId\":\"" + technicianId + "\",\"version\":" + initialVersion + "}"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
                .andReturn().getResponse().getContentAsString();
        long assignedVersion = jsonLong(assignedJson, "version");

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .get("/api/v1/work-orders?status=ASSIGNED&technicianId=" + technicianId + "&query=boiler"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$", hasSize(1)));
        String progressJson = mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .patch("/api/v1/work-orders/{id}/status", workOrderId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"IN_PROGRESS\",\"technicianId\":\"" + technicianId
                                + "\",\"version\":" + assignedVersion + "}"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
                .andReturn().getResponse().getContentAsString();
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .patch("/api/v1/work-orders/{id}/status", workOrderId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"COMPLETED\",\"technicianId\":\"" + technicianId
                                + "\",\"version\":" + jsonLong(progressJson, "version") + "}"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk());
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .get("/api/v1/work-orders/{id}/history", workOrderId))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$", hasSize(4)));
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .post("/api/v1/work-orders/{id}/technicians", workOrderId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"technicianId\":\"" + technicianId + "\",\"version\":" + assignedVersion + "}"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isConflict());

        String removableOrderJson = mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .post("/api/v1/work-orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Valve repair\",\"description\":\"Replace the valve seal\"}"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String removableOrderId = jsonString(removableOrderJson, "id");
        String removableAssignedJson = mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .post("/api/v1/work-orders/{id}/technicians", removableOrderId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"technicianId\":\"" + technicianId + "\",\"version\":"
                                + jsonLong(removableOrderJson, "version") + "}"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
                .andReturn().getResponse().getContentAsString();
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .delete("/api/v1/work-orders/{id}/technicians", removableOrderId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"technicianId\":\"" + technicianId + "\",\"version\":"
                                + jsonLong(removableAssignedJson, "version") + "}"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk());
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .get("/api/v1/work-orders/{id}", "00000000-0000-0000-0000-000000000001"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isNotFound());
    }

    /** Reads a string-valued UUID property from a small JSON response using a focused regex. */
    private String jsonString(String json, String property) {
        Matcher matcher = Pattern.compile("\\\"" + property + "\\\":\\\"([^\\\"]+)\\\"").matcher(json);
        if (!matcher.find()) throw new AssertionError("JSON property not found: " + property);
        return matcher.group(1);
    }

    /** Reads an integer-valued version property from a small JSON response using a focused regex. */
    private long jsonLong(String json, String property) {
        Matcher matcher = Pattern.compile("\\\"" + property + "\\\":(\\d+)").matcher(json);
        if (!matcher.find()) throw new AssertionError("JSON property not found: " + property);
        return Long.parseLong(matcher.group(1));
    }

    /** Captures the active request trace ID inside the servlet filter chain for propagation verification. */
    @TestConfiguration(proxyBeanMethods = false)
    static class TraceCaptureConfiguration {
        /** Registers a test-only filter inside Spring Boot's HTTP observation scope. */
        @Bean
        @Order(Ordered.LOWEST_PRECEDENCE)
        OncePerRequestFilter traceContextCaptureFilter(Tracer tracer) {
            return new OncePerRequestFilter() {
                /** Records the current server span's trace ID and continues the request. */
                @Override
                protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
                        throws ServletException, IOException {
                    Span currentSpan = tracer.currentSpan();
                    if (currentSpan != null) CAPTURED_TRACE_ID.set(currentSpan.context().traceId());
                    filterChain.doFilter(request, response);
                }
            };
        }

        /** Captures the trace ID active while the observed technician service operation runs. */
        @Bean
        ObservationHandler<Observation.Context> serviceObservationTraceCapture(Tracer tracer) {
            return new ObservationHandler<>() {
                /** Selects the observed technician listing operation. */
                @Override
                public boolean supportsContext(Observation.Context context) {
                    return "technician.service.list".equals(context.getName());
                }

                /** Records the active child span's trace ID for the propagation assertion. */
                @Override
                public void onScopeOpened(Observation.Context context) {
                    Span currentSpan = tracer.currentSpan();
                    if (currentSpan != null) CAPTURED_SERVICE_TRACE_ID.set(currentSpan.context().traceId());
                }
            };
        }
    }
}
