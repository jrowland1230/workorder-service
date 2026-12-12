package com.qts.orders.mapper;

import com.qts.orders.dto.CreateTechnicianRequest;
import com.qts.orders.dto.CreateWorkOrderRequest;
import com.qts.orders.entity.Technician;
import com.qts.orders.entity.WorkOrder;
import com.qts.orders.entity.WorkOrderAssignment;
import com.qts.orders.entity.WorkOrderChange;
import com.qts.orders.enums.WorkOrderChangeAction;
import com.qts.orders.enums.WorkOrderStatus;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Unit tests for MapStruct-generated DTO and entity conversions. */
class WorkOrderMapperTest {
    private final WorkOrderMapper workOrderMapper = new WorkOrderMapperImpl();

    /** Maps work-order create input and handles a null source. */
    @Test
    void mapsWorkOrderCreateRequest() {
        assertThat(workOrderMapper.toWorkOrder(null)).isNull();

        WorkOrder workOrder = workOrderMapper.toWorkOrder(
                new CreateWorkOrderRequest("Pump repair", "Replace the worn impeller"));

        assertThat(workOrder.getId()).isNotNull();
        assertThat(workOrder.getTitle()).isEqualTo("Pump repair");
        assertThat(workOrder.getDescription()).isEqualTo("Replace the worn impeller");
        assertThat(workOrder.getStatus()).isEqualTo(WorkOrderStatus.OPEN);
        assertThat(workOrder.getAssignments()).isEmpty();
    }

    /** Maps technician create input and technician response data, including null source cases. */
    @Test
    void mapsTechnicianCreateAndResponse() {
        assertThat(workOrderMapper.toTechnician(null)).isNull();
        assertThat(workOrderMapper.toTechnicianResponse((Technician) null)).isNull();

        Technician technician = workOrderMapper.toTechnician(
                new CreateTechnicianRequest("Riley Tech", "riley@example.test"));
        var response = workOrderMapper.toTechnicianResponse(technician);

        assertThat(response.id()).isEqualTo(technician.getId());
        assertThat(response.name()).isEqualTo("Riley Tech");
        assertThat(response.email()).isEqualTo("riley@example.test");
        assertThat(response.active()).isTrue();
        assertThat(response.createdAt()).isEqualTo(technician.getCreatedAt());
    }

    /** Maps work-order responses with empty, populated and null assignment collections. */
    @Test
    void mapsWorkOrderResponseWithAssignmentVariants() {
        assertThat(workOrderMapper.toWorkOrderResponse(null)).isNull();
        WorkOrder workOrder = new WorkOrder("Motor check", "Measure vibration levels");
        assertThat(workOrderMapper.toWorkOrderResponse(workOrder).technicians()).isEmpty();

        Technician technician = new Technician("Casey Tech", "casey@example.test");
        workOrder.assign(technician, "dispatcher");
        var assignedResponse = workOrderMapper.toWorkOrderResponse(workOrder);
        assertThat(assignedResponse.technicians()).hasSize(1);
        assertThat(assignedResponse.technicians().getFirst().id()).isEqualTo(technician.getId());

        ReflectionTestUtils.setField(workOrder, "assignments", null);
        assertThat(workOrderMapper.toWorkOrderResponse(workOrder).technicians()).isNull();
    }

    /** Maps audit event fields to the immutable response and handles a null source. */
    @Test
    void mapsWorkOrderChangeResponse() {
        assertThat(workOrderMapper.toWorkOrderChangeResponse(null)).isNull();
        UUID workOrderId = UUID.randomUUID();
        WorkOrderChange change = new WorkOrderChange(workOrderId, WorkOrderChangeAction.STATUS_CHANGED,
                "ASSIGNED", "IN_PROGRESS", "casey");

        var response = workOrderMapper.toWorkOrderChangeResponse(change);

        assertThat(response.workOrderId()).isEqualTo(workOrderId);
        assertThat(response.action()).isEqualTo(WorkOrderChangeAction.STATUS_CHANGED);
        assertThat(response.oldValue()).isEqualTo("ASSIGNED");
        assertThat(response.newValue()).isEqualTo("IN_PROGRESS");
        assertThat(response.actor()).isEqualTo("casey");
        assertThat(response.occurredAt()).isEqualTo(change.getOccurredAt());
    }

    /** Confirms mapping a single assignment uses its associated technician details. */
    @Test
    void mapsAssignmentToTechnicianResponse() {
        WorkOrder workOrder = new WorkOrder("Conveyor repair", "Replace the drive belt");
        Technician technician = new Technician("Jordan Tech", "jordan@example.test");
        workOrder.assign(technician, "dispatcher");
        WorkOrderAssignment assignment = workOrder.getAssignments().getFirst();

        var response = workOrderMapper.toTechnicianResponse(assignment);

        assertThat(response.id()).isEqualTo(technician.getId());
        assertThat(response.name()).isEqualTo("Jordan Tech");
        assertThat(response.createdAt()).isEqualTo(technician.getCreatedAt());
    }
}
