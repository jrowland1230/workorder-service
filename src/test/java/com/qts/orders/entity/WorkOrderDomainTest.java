package com.qts.orders.entity;

import com.qts.orders.enums.WorkOrderChangeAction;
import com.qts.orders.enums.WorkOrderStatus;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Unit tests for work-order domain invariants and assignment value objects. */
class WorkOrderDomainTest {
    /** Verifies assigning multiple technicians moves an open order to ASSIGNED only once. */
    @Test
    void assignsSeveralTechniciansAndMovesToAssigned() {
        WorkOrder workOrder = new WorkOrder("Inspect boiler", "Check pressure valve");
        Technician first = new Technician("Riley", "riley@example.test");
        Technician second = new Technician("Sam", "sam@example.test");

        workOrder.assign(first, "dispatcher");
        workOrder.assign(second, "dispatcher");

        assertThat(workOrder.getStatus()).isEqualTo(WorkOrderStatus.ASSIGNED);
        assertThat(workOrder.getAssignments()).hasSize(2);
        assertThat(workOrder.getAssignments()).extracting(a -> a.getTechnician().getId())
                .containsExactly(first.getId(), second.getId());
        assertThat(workOrder.getVersion()).isZero();
    }

    /** Verifies a technician cannot be assigned twice to one work order. */
    @Test
    void rejectsDuplicateTechnicianAssignment() {
        WorkOrder workOrder = new WorkOrder("Repair fan", "Replace bearing");
        Technician technician = new Technician("Taylor", "taylor@example.test");
        workOrder.assign(technician, "dispatcher");

        assertThatThrownBy(() -> workOrder.assign(technician, "dispatcher"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("already assigned");
        assertThat(workOrder.getAssignments()).hasSize(1);
    }

    /** Verifies assignment is rejected after the work-order lifecycle has started. */
    @Test
    void rejectsAssignmentsAfterWorkStartsOrFinishes() {
        WorkOrder inProgress = assignedOrder();
        inProgress.changeStatus(WorkOrderStatus.IN_PROGRESS);
        assertThatThrownBy(() -> inProgress.assign(new Technician("Lee", "lee@example.test"), "dispatcher"))
                .isInstanceOf(IllegalStateException.class);

        WorkOrder completed = assignedOrder();
        completed.changeStatus(WorkOrderStatus.COMPLETED);
        assertThatThrownBy(() -> completed.assign(new Technician("Lee", "lee2@example.test"), "dispatcher"))
                .isInstanceOf(IllegalStateException.class);
    }

    /** Verifies removing the final technician resets an unstarted work order to OPEN. */
    @Test
    void unassignsTechniciansAndReopensWhenTheLastAssignmentIsRemoved() {
        WorkOrder workOrder = new WorkOrder("Check lift", "Inspect cable");
        Technician first = new Technician("Morgan", "morgan@example.test");
        Technician second = new Technician("Casey", "casey@example.test");
        workOrder.assign(first, "dispatcher");
        workOrder.assign(second, "dispatcher");

        workOrder.unassign(first);
        assertThat(workOrder.getStatus()).isEqualTo(WorkOrderStatus.ASSIGNED);
        assertThat(workOrder.getAssignments()).hasSize(1);

        workOrder.unassign(second);
        assertThat(workOrder.getStatus()).isEqualTo(WorkOrderStatus.OPEN);
        assertThat(workOrder.getAssignments()).isEmpty();
    }

    /** Verifies unassignment rejects missing assignments and orders that have started. */
    @Test
    void rejectsInvalidUnassignment() {
        WorkOrder open = new WorkOrder("Check lift", "Inspect cable");
        Technician technician = new Technician("Morgan", "morgan2@example.test");
        assertThatThrownBy(() -> open.unassign(technician)).isInstanceOf(IllegalArgumentException.class);

        WorkOrder inProgress = assignedOrder();
        inProgress.changeStatus(WorkOrderStatus.IN_PROGRESS);
        assertThatThrownBy(() -> inProgress.unassign(inProgress.getAssignments().getFirst().getTechnician()))
                .isInstanceOf(IllegalStateException.class);
    }

    /** Verifies lifecycle changes update the modified instant. */
    @Test
    void touchesWorkOrderWhenItsStatusChanges() {
        WorkOrder workOrder = assignedOrder();
        var before = workOrder.getUpdatedAt();

        workOrder.changeStatus(WorkOrderStatus.IN_PROGRESS);

        assertThat(workOrder.getUpdatedAt()).isAfterOrEqualTo(before);
    }

    /** Verifies technician and assignment accessors expose identifiers and assignment metadata. */
    @Test
    void exposesTechnicianAndAssignmentData() {
        WorkOrder workOrder = new WorkOrder("Pump", "Inspect");
        Technician technician = new Technician("Robin", "robin@example.test");
        WorkOrderAssignment assignment = new WorkOrderAssignment(workOrder, technician, "planner");

        assertThat(technician.getId()).isNotNull();
        assertThat(technician.getName()).isEqualTo("Robin");
        assertThat(technician.getEmail()).isEqualTo("robin@example.test");
        assertThat(technician.isActive()).isTrue();
        assertThat(technician.getCreatedAt()).isNotNull();
        assertThat(assignment.getTechnician()).isSameAs(technician);
        assertThat(assignment.getAssignedBy()).isEqualTo("planner");
        assertThat(assignment.getAssignedAt()).isNotNull();
    }

    /** Verifies composite assignment keys compare and hash by both UUID components. */
    @Test
    void comparesAssignmentKeysByWorkOrderAndTechnician() {
        UUID orderId = UUID.randomUUID();
        UUID technicianId = UUID.randomUUID();
        WorkOrderAssignmentId first = new WorkOrderAssignmentId(orderId, technicianId);
        WorkOrderAssignmentId equal = new WorkOrderAssignmentId(orderId, technicianId);
        WorkOrderAssignmentId different = new WorkOrderAssignmentId(orderId, UUID.randomUUID());

        assertThat(first).isEqualTo(equal);
        assertThat(first.hashCode()).isEqualTo(equal.hashCode());
        assertThat(first).isNotEqualTo(different);
        assertThat(first.getWorkOrderId()).isEqualTo(orderId);
        assertThat(first.getTechnicianId()).isEqualTo(technicianId);
    }

    /** Verifies audit event accessors retain the event type, actor and values. */
    @Test
    void exposesAuditEventDetails() {
        UUID workOrderId = UUID.randomUUID();
        WorkOrderChange change = new WorkOrderChange(workOrderId, WorkOrderChangeAction.STATUS_CHANGED,
                "ASSIGNED", "IN_PROGRESS", "technician-1");

        assertThat(change.getWorkOrderId()).isEqualTo(workOrderId);
        assertThat(change.getAction()).isEqualTo(WorkOrderChangeAction.STATUS_CHANGED);
        assertThat(change.getOldValue()).isEqualTo("ASSIGNED");
        assertThat(change.getNewValue()).isEqualTo("IN_PROGRESS");
        assertThat(change.getActor()).isEqualTo("technician-1");
        assertThat(change.getOccurredAt()).isNotNull();
    }

    /** Builds a work order with one assignment for state-transition tests. */
    private WorkOrder assignedOrder() {
        WorkOrder workOrder = new WorkOrder("Inspect motor", "Measure vibration");
        workOrder.assign(new Technician("Jamie", "jamie-" + UUID.randomUUID() + "@example.test"), "dispatcher");
        return workOrder;
    }
}
