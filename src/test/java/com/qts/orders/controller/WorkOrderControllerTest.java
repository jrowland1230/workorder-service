package com.qts.orders.controller;

import com.qts.orders.dto.AssignTechnicianRequest;
import com.qts.orders.dto.CreateWorkOrderRequest;
import com.qts.orders.dto.UnassignTechnicianRequest;
import com.qts.orders.dto.UpdateWorkOrderStatusRequest;
import com.qts.orders.dto.WorkOrderChangeResponse;
import com.qts.orders.dto.WorkOrderResponse;
import com.qts.orders.enums.WorkOrderChangeAction;
import com.qts.orders.enums.WorkOrderStatus;
import com.qts.orders.exception.BusinessConflictException;
import com.qts.orders.exception.ResourceNotFoundException;
import com.qts.orders.service.WorkOrderService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Unit tests for work-order endpoint delegation, actor selection and error propagation. */
@ExtendWith(MockitoExtension.class)
class WorkOrderControllerTest {
    @Mock private WorkOrderService workOrderService;
    @InjectMocks private WorkOrderController workOrderController;

    /** Creates a work order and forwards the authenticated principal as its audit actor. */
    @Test
    void createsWorkOrderForAuthenticatedPrincipal() {
        CreateWorkOrderRequest request = createRequest();
        WorkOrderResponse expected = workOrderResponse();
        when(workOrderService.createWorkOrder(request, "dispatcher")).thenReturn(expected);

        assertThat(workOrderController.createWorkOrder(request, () -> "dispatcher", servletRequest())).isEqualTo(expected);

        verify(workOrderService).createWorkOrder(request, "dispatcher");
    }

    /** Uses the explicit anonymous actor and propagates work-order creation failures. */
    @Test
    void usesAnonymousActorAndPropagatesCreateFailure() {
        CreateWorkOrderRequest request = createRequest();
        RuntimeException failure = new IllegalArgumentException("Rejected request");
        when(workOrderService.createWorkOrder(request, "anonymous")).thenThrow(failure);

        assertThatThrownBy(() -> workOrderController.createWorkOrder(request, null, servletRequest()))
                .isSameAs(failure);
    }

    /** Retrieves a work order by UUID. */
    @Test
    void getsWorkOrder() {
        UUID id = UUID.randomUUID();
        WorkOrderResponse expected = workOrderResponse();
        when(workOrderService.getWorkOrder(id)).thenReturn(expected);

        assertThat(workOrderController.getWorkOrder(id, servletRequest())).isEqualTo(expected);
    }

    /** Propagates missing work-order errors for centralized HTTP 404 handling. */
    @Test
    void propagatesMissingWorkOrder() {
        UUID id = UUID.randomUUID();
        ResourceNotFoundException failure = new ResourceNotFoundException("Work order not found");
        when(workOrderService.getWorkOrder(id)).thenThrow(failure);

        assertThatThrownBy(() -> workOrderController.getWorkOrder(id, servletRequest())).isSameAs(failure);
    }

    /** Forwards all optional search filters and returns the service results. */
    @Test
    void searchesWithBusinessFilters() {
        UUID technicianId = UUID.randomUUID();
        WorkOrderResponse expected = workOrderResponse();
        when(workOrderService.searchWorkOrders(WorkOrderStatus.ASSIGNED, technicianId, "boiler"))
                .thenReturn(List.of(expected));

        assertThat(workOrderController.searchWorkOrders("assigned", technicianId, "boiler", servletRequest()))
                .containsExactly(expected);
    }

    /** Rejects unknown lifecycle stages as client errors instead of passing them to persistence. */
    @Test
    void rejectsInvalidStatusFilter() {
        assertThatThrownBy(() -> workOrderController.searchWorkOrders("not-a-stage", null, null, servletRequest()))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        exception -> assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
    }

    /** Propagates search failures instead of disguising a backend error as an empty result. */
    @Test
    void propagatesSearchFailure() {
        RuntimeException failure = new IllegalStateException("Search unavailable");
        when(workOrderService.searchWorkOrders(null, null, null)).thenThrow(failure);

        assertThatThrownBy(() -> workOrderController.searchWorkOrders(null, null, null, servletRequest()))
                .isSameAs(failure);
    }

    /** Assigns a technician using the request version and anonymous actor fallback. */
    @Test
    void assignsTechnician() {
        UUID workOrderId = UUID.randomUUID();
        AssignTechnicianRequest request = new AssignTechnicianRequest(UUID.randomUUID(), 3L);
        WorkOrderResponse expected = workOrderResponse();
        when(workOrderService.assignTechnician(workOrderId, request, "anonymous")).thenReturn(expected);

        assertThat(workOrderController.assignTechnician(workOrderId, request, null, servletRequest())).isEqualTo(expected);
    }

    /** Propagates stale-version or invalid-assignment conflicts to centralized HTTP 409 handling. */
    @Test
    void propagatesAssignmentConflict() {
        UUID workOrderId = UUID.randomUUID();
        AssignTechnicianRequest request = new AssignTechnicianRequest(UUID.randomUUID(), 3L);
        BusinessConflictException failure = new BusinessConflictException("Stale version");
        when(workOrderService.assignTechnician(workOrderId, request, "dispatcher")).thenThrow(failure);

        assertThatThrownBy(() -> workOrderController.assignTechnician(workOrderId, request, () -> "dispatcher", servletRequest()))
                .isSameAs(failure);
    }

    /** Removes a technician assignment and forwards the authenticated actor. */
    @Test
    void unassignsTechnician() {
        UUID workOrderId = UUID.randomUUID();
        UnassignTechnicianRequest request = new UnassignTechnicianRequest(UUID.randomUUID(), 4L);
        WorkOrderResponse expected = workOrderResponse();
        when(workOrderService.unassignTechnician(workOrderId, request, "dispatcher")).thenReturn(expected);

        assertThat(workOrderController.unassignTechnician(workOrderId, request, () -> "dispatcher", servletRequest()))
                .isEqualTo(expected);
    }

    /** Propagates removal conflicts, including attempts made after work starts. */
    @Test
    void propagatesUnassignmentConflict() {
        UUID workOrderId = UUID.randomUUID();
        UnassignTechnicianRequest request = new UnassignTechnicianRequest(UUID.randomUUID(), 4L);
        BusinessConflictException failure = new BusinessConflictException("Work has started");
        when(workOrderService.unassignTechnician(workOrderId, request, "dispatcher")).thenThrow(failure);

        assertThatThrownBy(() -> workOrderController.unassignTechnician(workOrderId, request, () -> "dispatcher", servletRequest()))
                .isSameAs(failure);
    }

    /** Advances the status and passes the principal name as the audit actor. */
    @Test
    void updatesWorkOrderStatus() {
        UUID workOrderId = UUID.randomUUID();
        UpdateWorkOrderStatusRequest request = new UpdateWorkOrderStatusRequest(
                WorkOrderStatus.IN_PROGRESS, UUID.randomUUID(), 5L);
        WorkOrderResponse expected = workOrderResponse();
        when(workOrderService.updateStatus(workOrderId, request, "technician")).thenReturn(expected);

        assertThat(workOrderController.updateStatus(workOrderId, request, () -> "technician", servletRequest()))
                .isEqualTo(expected);
    }

    /** Propagates invalid lifecycle transitions and stale-version conflicts. */
    @Test
    void propagatesStatusConflict() {
        UUID workOrderId = UUID.randomUUID();
        UpdateWorkOrderStatusRequest request = new UpdateWorkOrderStatusRequest(
                WorkOrderStatus.COMPLETED, UUID.randomUUID(), 5L);
        BusinessConflictException failure = new BusinessConflictException("Invalid transition");
        when(workOrderService.updateStatus(workOrderId, request, "technician")).thenThrow(failure);

        assertThatThrownBy(() -> workOrderController.updateStatus(workOrderId, request, () -> "technician", servletRequest()))
                .isSameAs(failure);
    }

    /** Returns the chronological audit history from the service. */
    @Test
    void getsWorkOrderHistory() {
        UUID workOrderId = UUID.randomUUID();
        WorkOrderChangeResponse change = new WorkOrderChangeResponse(UUID.randomUUID(), workOrderId,
                WorkOrderChangeAction.CREATED, null, "OPEN", "dispatcher", Instant.now());
        when(workOrderService.getHistory(workOrderId)).thenReturn(List.of(change));

        assertThat(workOrderController.getHistory(workOrderId, servletRequest())).containsExactly(change);
    }

    /** Propagates missing-order history errors for centralized HTTP 404 handling. */
    @Test
    void propagatesMissingHistoryWorkOrder() {
        UUID workOrderId = UUID.randomUUID();
        ResourceNotFoundException failure = new ResourceNotFoundException("Work order not found");
        when(workOrderService.getHistory(workOrderId)).thenThrow(failure);

        assertThatThrownBy(() -> workOrderController.getHistory(workOrderId, servletRequest())).isSameAs(failure);
    }

    /** Builds a valid work-order creation payload. */
    private CreateWorkOrderRequest createRequest() {
        return new CreateWorkOrderRequest("Boiler inspection", "Inspect the east boiler");
    }

    /** Builds a work-order response for endpoint delegation assertions. */
    private WorkOrderResponse workOrderResponse() {
        return new WorkOrderResponse(UUID.randomUUID(), "Boiler inspection", "Inspect the east boiler",
                WorkOrderStatus.ASSIGNED, 2L, Instant.now(), Instant.now(), List.of());
    }

    /** Supplies a request URI for the controller's request logger. */
    private MockHttpServletRequest servletRequest() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRequestURI("/api/v1/work-orders");
        return request;
    }
}
