package com.qts.orders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** PostgreSQL integration test for the full create, assign, progress, search and audit workflow. */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest
class WorkOrderWorkflowIntegrationTest {
    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16");

    @Autowired private TechnicianService technicianService;
    @Autowired private WorkOrderService workOrderService;
    @Autowired private MeterRegistry meterRegistry;

    /** Demonstrates two technicians modifying one order, version conflict detection and immutable history. */
    @Test
    void createsAssignsProgressesSearchesAndAuditsWorkOrder() {
        var technicianOne = technicianService.createTechnician(new CreateTechnicianRequest("Avery Tech", "avery@example.test"));
        var technicianTwo = technicianService.createTechnician(new CreateTechnicianRequest("Blake Tech", "blake@example.test"));
        WorkOrderResponse created = workOrderService.createWorkOrder(new CreateWorkOrderRequest("Pump inspection", "Inspect and repair the north pump"), "dispatcher");
        assertThat(created.status()).isEqualTo(WorkOrderStatus.OPEN);

        WorkOrderResponse assignedOnce = workOrderService.assignTechnician(created.id(), new AssignTechnicianRequest(technicianOne.id(), "dispatcher", created.version()));
        WorkOrderResponse assignedTwice = workOrderService.assignTechnician(created.id(), new AssignTechnicianRequest(technicianTwo.id(), "dispatcher", assignedOnce.version()));
        WorkOrderResponse inProgress = workOrderService.updateStatus(created.id(), new UpdateWorkOrderStatusRequest(
                WorkOrderStatus.IN_PROGRESS, technicianTwo.id(), "blake", assignedTwice.version()));
        assertThat(inProgress.status()).isEqualTo(WorkOrderStatus.IN_PROGRESS);
        assertThat(inProgress.technicians()).extracting("id").containsExactlyInAnyOrder(technicianOne.id(), technicianTwo.id());

        assertThatThrownBy(() -> workOrderService.updateStatus(created.id(), new UpdateWorkOrderStatusRequest(
                WorkOrderStatus.COMPLETED, technicianOne.id(), "avery", assignedTwice.version())))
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
}
