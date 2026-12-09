package com.qts.orders.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.qts.orders.dto.AssignTechnicianRequest;
import com.qts.orders.dto.CreateWorkOrderRequest;
import com.qts.orders.dto.TechnicianResponse;
import com.qts.orders.dto.UnassignTechnicianRequest;
import com.qts.orders.dto.UpdateWorkOrderStatusRequest;
import com.qts.orders.dto.WorkOrderChangeResponse;
import com.qts.orders.dto.WorkOrderResponse;
import com.qts.orders.entity.Technician;
import com.qts.orders.entity.WorkOrder;
import com.qts.orders.entity.WorkOrderChange;
import com.qts.orders.enums.WorkOrderChangeAction;
import com.qts.orders.enums.WorkOrderStatus;
import com.qts.orders.exception.BusinessConflictException;
import com.qts.orders.exception.ResourceNotFoundException;
import com.qts.orders.mapper.WorkOrderMapper;
import com.qts.orders.repository.TechnicianRepository;
import com.qts.orders.repository.WorkOrderChangeRepository;
import com.qts.orders.repository.WorkOrderRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

/** Unit tests for work-order use-case success, validation and conflict paths. */
@ExtendWith(MockitoExtension.class)
class WorkOrderServiceImplTest {
    @Mock private WorkOrderRepository workOrderRepository;
    @Mock private TechnicianRepository technicianRepository;
    @Mock private WorkOrderChangeRepository workOrderChangeRepository;
    @Mock private WorkOrderMapper workOrderMapper;
    @InjectMocks private WorkOrderServiceImpl workOrderService;

    /** Creates a work order and records the initial state in the audit stream. */
    @Test
    void createsOrderAndWritesCreationEvent() {
        CreateWorkOrderRequest request = new CreateWorkOrderRequest("Pump inspection", "Inspect north pump");
        WorkOrder workOrder = new WorkOrder(request.title(), request.description());
        when(workOrderMapper.toWorkOrder(request)).thenReturn(workOrder);
        when(workOrderRepository.saveAndFlush(workOrder)).thenReturn(workOrder);
        when(workOrderMapper.toWorkOrderResponse(workOrder)).thenAnswer(invocation -> response(invocation.getArgument(0)));

        WorkOrderResponse result = workOrderService.createWorkOrder(request, "dispatcher");

        assertThat(result.id()).isEqualTo(workOrder.getId());
        ArgumentCaptor<WorkOrderChange> event = ArgumentCaptor.forClass(WorkOrderChange.class);
        verify(workOrderChangeRepository).save(event.capture());
        assertThat(event.getValue().getAction()).isEqualTo(WorkOrderChangeAction.CREATED);
        assertThat(event.getValue().getNewValue()).isEqualTo("OPEN");
        assertThat(event.getValue().getActor()).isEqualTo("dispatcher");
    }

    /** Loads an existing work order and maps it to a response. */
    @Test
    void getsExistingOrder() {
        WorkOrder workOrder = new WorkOrder("Fan", "Inspect bearing");
        when(workOrderRepository.findDetailedById(workOrder.getId())).thenReturn(Optional.of(workOrder));
        when(workOrderMapper.toWorkOrderResponse(workOrder)).thenAnswer(invocation -> response(invocation.getArgument(0)));

        assertThat(workOrderService.getWorkOrder(workOrder.getId()).id()).isEqualTo(workOrder.getId());
    }

    /** Reports not found when a work-order UUID does not exist. */
    @Test
    void rejectsUnknownOrderOnGet() {
        UUID id = UUID.randomUUID();
        when(workOrderRepository.findDetailedById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> workOrderService.getWorkOrder(id)).isInstanceOf(ResourceNotFoundException.class);
    }

    /** Normalizes blank text to no text filter and maps all returned orders. */
    @Test
    void searchesWithOptionalCriteria() {
        WorkOrder workOrder = new WorkOrder("Fan", "Inspect bearing");
        when(workOrderRepository.search(null, null, null)).thenReturn(List.of(workOrder));
        when(workOrderMapper.toWorkOrderResponse(workOrder)).thenAnswer(invocation -> response(invocation.getArgument(0)));

        assertThat(workOrderService.searchWorkOrders(null, null, "   "))
                .extracting(WorkOrderResponse::id).containsExactly(workOrder.getId());
    }

    /** Assigns an active technician, advances the versioned order state and records the audit event. */
    @Test
    void assignsActiveTechnicianAndAuditsAssignment() {
        WorkOrder workOrder = new WorkOrder("Fan", "Replace bearing");
        Technician technician = new Technician("Dana", "dana@example.test");
        when(workOrderRepository.findDetailedById(workOrder.getId())).thenReturn(Optional.of(workOrder));
        when(technicianRepository.findById(technician.getId())).thenReturn(Optional.of(technician));
        when(workOrderRepository.saveAndFlush(workOrder)).thenReturn(workOrder);
        when(workOrderMapper.toWorkOrderResponse(workOrder)).thenAnswer(invocation -> response(invocation.getArgument(0)));

        WorkOrderResponse updated = workOrderService.assignTechnician(workOrder.getId(),
                new AssignTechnicianRequest(technician.getId(), 0L), "dispatcher");

        assertThat(updated.status()).isEqualTo(WorkOrderStatus.ASSIGNED);
        assertThat(workOrder.getAssignments()).hasSize(1);
        ArgumentCaptor<WorkOrderChange> event = ArgumentCaptor.forClass(WorkOrderChange.class);
        verify(workOrderChangeRepository).save(event.capture());
        assertThat(event.getValue().getAction()).isEqualTo(WorkOrderChangeAction.TECHNICIAN_ASSIGNED);
        assertThat(event.getValue().getNewValue()).isEqualTo(technician.getId().toString());
    }

    /** Rejects a stale assignment request before looking up or mutating the technician. */
    @Test
    void rejectsStaleAssignmentVersion() {
        WorkOrder workOrder = new WorkOrder("Fan", "Replace bearing");
        when(workOrderRepository.findDetailedById(workOrder.getId())).thenReturn(Optional.of(workOrder));

        assertThatThrownBy(() -> workOrderService.assignTechnician(workOrder.getId(),
                new AssignTechnicianRequest(UUID.randomUUID(), 1L), "dispatcher"))
                .isInstanceOf(BusinessConflictException.class).hasMessageContaining("stale");
        verify(technicianRepository, never()).findById(any());
    }

    /** Rejects assigning a technician that does not exist. */
    @Test
    void rejectsMissingTechnicianAssignment() {
        WorkOrder workOrder = new WorkOrder("Fan", "Replace bearing");
        UUID technicianId = UUID.randomUUID();
        when(workOrderRepository.findDetailedById(workOrder.getId())).thenReturn(Optional.of(workOrder));
        when(technicianRepository.findById(technicianId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> workOrderService.assignTechnician(workOrder.getId(),
                new AssignTechnicianRequest(technicianId, 0L), "dispatcher"))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    /** Rejects inactive technicians for new assignments. */
    @Test
    void rejectsInactiveTechnicianAssignment() {
        WorkOrder workOrder = new WorkOrder("Fan", "Replace bearing");
        Technician technician = new Technician("Dana", "dana-inactive@example.test");
        ReflectionTestUtils.setField(technician, "active", false);
        when(workOrderRepository.findDetailedById(workOrder.getId())).thenReturn(Optional.of(workOrder));
        when(technicianRepository.findById(technician.getId())).thenReturn(Optional.of(technician));

        assertThatThrownBy(() -> workOrderService.assignTechnician(workOrder.getId(),
                new AssignTechnicianRequest(technician.getId(), 0L), "dispatcher"))
                .isInstanceOf(BusinessConflictException.class).hasMessageContaining("Inactive");
    }

    /** Rejects an assignment when the order has already started. */
    @Test
    void rejectsAssignmentAfterWorkStarts() {
        WorkOrder workOrder = assignedOrder();
        workOrder.changeStatus(WorkOrderStatus.IN_PROGRESS);
        Technician another = new Technician("Dana", "dana-late@example.test");
        when(workOrderRepository.findDetailedById(workOrder.getId())).thenReturn(Optional.of(workOrder));
        when(technicianRepository.findById(another.getId())).thenReturn(Optional.of(another));

        assertThatThrownBy(() -> workOrderService.assignTechnician(workOrder.getId(),
                new AssignTechnicianRequest(another.getId(), 0L), "dispatcher"))
                .isInstanceOf(BusinessConflictException.class).hasMessageContaining("work starts");
    }

    /** Removes an assignment and records the technician UUID in the audit event. */
    @Test
    void unassignsTechnicianAndAuditsRemoval() {
        WorkOrder workOrder = assignedOrder();
        Technician technician = workOrder.getAssignments().getFirst().getTechnician();
        when(workOrderRepository.findDetailedById(workOrder.getId())).thenReturn(Optional.of(workOrder));
        when(technicianRepository.findById(technician.getId())).thenReturn(Optional.of(technician));
        when(workOrderRepository.saveAndFlush(workOrder)).thenReturn(workOrder);
        when(workOrderMapper.toWorkOrderResponse(workOrder)).thenAnswer(invocation -> response(invocation.getArgument(0)));

        WorkOrderResponse updated = workOrderService.unassignTechnician(workOrder.getId(),
                new UnassignTechnicianRequest(technician.getId(), 0L), "dispatcher");

        assertThat(updated.status()).isEqualTo(WorkOrderStatus.OPEN);
        ArgumentCaptor<WorkOrderChange> event = ArgumentCaptor.forClass(WorkOrderChange.class);
        verify(workOrderChangeRepository).save(event.capture());
        assertThat(event.getValue().getAction()).isEqualTo(WorkOrderChangeAction.TECHNICIAN_REMOVED);
        assertThat(event.getValue().getOldValue()).isEqualTo(technician.getId().toString());
    }

    /** Rejects removal when the technician UUID does not exist. */
    @Test
    void rejectsUnassigningMissingTechnician() {
        WorkOrder workOrder = new WorkOrder("Fan", "Inspect");
        UUID technicianId = UUID.randomUUID();
        when(workOrderRepository.findDetailedById(workOrder.getId())).thenReturn(Optional.of(workOrder));
        when(technicianRepository.findById(technicianId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> workOrderService.unassignTechnician(workOrder.getId(),
                new UnassignTechnicianRequest(technicianId, 0L), "dispatcher"))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    /** Rejects removing assignments after work has started. */
    @Test
    void rejectsUnassigningAfterWorkStarts() {
        WorkOrder workOrder = assignedOrder();
        workOrder.changeStatus(WorkOrderStatus.IN_PROGRESS);
        Technician technician = workOrder.getAssignments().getFirst().getTechnician();
        when(workOrderRepository.findDetailedById(workOrder.getId())).thenReturn(Optional.of(workOrder));
        when(technicianRepository.findById(technician.getId())).thenReturn(Optional.of(technician));

        assertThatThrownBy(() -> workOrderService.unassignTechnician(workOrder.getId(),
                new UnassignTechnicianRequest(technician.getId(), 0L), "dispatcher"))
                .isInstanceOf(BusinessConflictException.class).hasMessageContaining("after work has started");
    }

    /** Rejects removing a technician who is not assigned to the order. */
    @Test
    void rejectsUnassigningTechnicianWhoIsNotAssigned() {
        WorkOrder workOrder = new WorkOrder("Fan", "Inspect");
        Technician technician = new Technician("Dana", "dana-not-assigned@example.test");
        when(workOrderRepository.findDetailedById(workOrder.getId())).thenReturn(Optional.of(workOrder));
        when(technicianRepository.findById(technician.getId())).thenReturn(Optional.of(technician));

        assertThatThrownBy(() -> workOrderService.unassignTechnician(workOrder.getId(),
                new UnassignTechnicianRequest(technician.getId(), 0L), "dispatcher"))
                .isInstanceOf(BusinessConflictException.class).hasMessageContaining("not assigned");
    }

    /** Completes an in-progress order when the requesting technician is assigned. */
    @Test
    void completesInProgressOrderForAssignedTechnician() {
        WorkOrder workOrder = assignedOrder();
        workOrder.changeStatus(WorkOrderStatus.IN_PROGRESS);
        Technician technician = workOrder.getAssignments().getFirst().getTechnician();
        when(workOrderRepository.findDetailedById(workOrder.getId())).thenReturn(Optional.of(workOrder));
        when(workOrderRepository.saveAndFlush(workOrder)).thenReturn(workOrder);
        when(workOrderMapper.toWorkOrderResponse(workOrder)).thenAnswer(invocation -> response(invocation.getArgument(0)));

        WorkOrderResponse updated = workOrderService.updateStatus(workOrder.getId(),
                new UpdateWorkOrderStatusRequest(WorkOrderStatus.COMPLETED, technician.getId(), 0L), "tech");

        assertThat(updated.status()).isEqualTo(WorkOrderStatus.COMPLETED);
        ArgumentCaptor<WorkOrderChange> event = ArgumentCaptor.forClass(WorkOrderChange.class);
        verify(workOrderChangeRepository).save(event.capture());
        assertThat(event.getValue().getOldValue()).isEqualTo("IN_PROGRESS");
        assertThat(event.getValue().getNewValue()).isEqualTo("COMPLETED");
    }

    /** Allows cancellation from ASSIGNED and IN_PROGRESS states for an assigned technician. */
    @Test
    void cancelsAssignedOrInProgressOrder() {
        WorkOrder assigned = assignedOrder();
        Technician assignedTechnician = assigned.getAssignments().getFirst().getTechnician();
        when(workOrderRepository.findDetailedById(assigned.getId())).thenReturn(Optional.of(assigned));
        when(workOrderRepository.saveAndFlush(assigned)).thenReturn(assigned);
        when(workOrderMapper.toWorkOrderResponse(assigned)).thenAnswer(invocation -> response(invocation.getArgument(0)));
        assertThat(workOrderService.updateStatus(assigned.getId(),
                new UpdateWorkOrderStatusRequest(WorkOrderStatus.CANCELLED, assignedTechnician.getId(), 0L), "tech").status())
                .isEqualTo(WorkOrderStatus.CANCELLED);

        WorkOrder inProgress = assignedOrder();
        inProgress.changeStatus(WorkOrderStatus.IN_PROGRESS);
        Technician workingTechnician = inProgress.getAssignments().getFirst().getTechnician();
        when(workOrderRepository.findDetailedById(inProgress.getId())).thenReturn(Optional.of(inProgress));
        when(workOrderRepository.saveAndFlush(inProgress)).thenReturn(inProgress);
        when(workOrderMapper.toWorkOrderResponse(inProgress)).thenAnswer(invocation -> response(invocation.getArgument(0)));
        assertThat(workOrderService.updateStatus(inProgress.getId(),
                new UpdateWorkOrderStatusRequest(WorkOrderStatus.CANCELLED, workingTechnician.getId(), 0L), "tech").status())
                .isEqualTo(WorkOrderStatus.CANCELLED);
    }

    /** Rejects a status update from a technician who is not assigned to the order. */
    @Test
    void rejectsStatusUpdateFromUnassignedTechnician() {
        WorkOrder workOrder = assignedOrder();
        when(workOrderRepository.findDetailedById(workOrder.getId())).thenReturn(Optional.of(workOrder));

        assertThatThrownBy(() -> workOrderService.updateStatus(workOrder.getId(),
                new UpdateWorkOrderStatusRequest(WorkOrderStatus.IN_PROGRESS, UUID.randomUUID(), 0L), "other-tech"))
                .isInstanceOf(BusinessConflictException.class).hasMessageContaining("Only an assigned technician");
    }

    /** Rejects status transitions outside the declared lifecycle state machine. */
    @Test
    void rejectsUnsupportedStatusTransitions() {
        WorkOrder open = assignedOrder();
        Technician technician = open.getAssignments().getFirst().getTechnician();
        open.changeStatus(WorkOrderStatus.OPEN);
        when(workOrderRepository.findDetailedById(open.getId())).thenReturn(Optional.of(open));
        assertThatThrownBy(() -> workOrderService.updateStatus(open.getId(),
                new UpdateWorkOrderStatusRequest(WorkOrderStatus.IN_PROGRESS, technician.getId(), 0L), "tech"))
                .isInstanceOf(BusinessConflictException.class).hasMessageContaining("Unsupported");

        WorkOrder completed = assignedOrder();
        Technician completedTech = completed.getAssignments().getFirst().getTechnician();
        completed.changeStatus(WorkOrderStatus.COMPLETED);
        when(workOrderRepository.findDetailedById(completed.getId())).thenReturn(Optional.of(completed));
        assertThatThrownBy(() -> workOrderService.updateStatus(completed.getId(),
                new UpdateWorkOrderStatusRequest(WorkOrderStatus.CANCELLED, completedTech.getId(), 0L), "tech"))
                .isInstanceOf(BusinessConflictException.class).hasMessageContaining("Unsupported");

        WorkOrder cancelled = assignedOrder();
        Technician cancelledTech = cancelled.getAssignments().getFirst().getTechnician();
        cancelled.changeStatus(WorkOrderStatus.CANCELLED);
        when(workOrderRepository.findDetailedById(cancelled.getId())).thenReturn(Optional.of(cancelled));
        assertThatThrownBy(() -> workOrderService.updateStatus(cancelled.getId(),
                new UpdateWorkOrderStatusRequest(WorkOrderStatus.IN_PROGRESS, cancelledTech.getId(), 0L), "tech"))
                .isInstanceOf(BusinessConflictException.class).hasMessageContaining("Unsupported");
    }

    /** Rejects a stale status request and confirms it does not write an audit event. */
    @Test
    void rejectsStaleStatusVersion() {
        WorkOrder workOrder = assignedOrder();
        Technician technician = workOrder.getAssignments().getFirst().getTechnician();
        when(workOrderRepository.findDetailedById(workOrder.getId())).thenReturn(Optional.of(workOrder));

        assertThatThrownBy(() -> workOrderService.updateStatus(workOrder.getId(),
                new UpdateWorkOrderStatusRequest(WorkOrderStatus.IN_PROGRESS, technician.getId(), 8L), "tech"))
                .isInstanceOf(BusinessConflictException.class).hasMessageContaining("stale");
        verify(workOrderChangeRepository, never()).save(any());
    }

    /** Returns audit events in chronological order for an existing order. */
    @Test
    void returnsWorkOrderHistory() {
        WorkOrder workOrder = new WorkOrder("Fan", "Inspect");
        WorkOrderChange change = new WorkOrderChange(workOrder.getId(), WorkOrderChangeAction.CREATED, null, "OPEN", "dispatcher");
        WorkOrderChangeResponse expected = new WorkOrderChangeResponse(UUID.randomUUID(), workOrder.getId(),
                WorkOrderChangeAction.CREATED, null, "OPEN", "dispatcher", change.getOccurredAt());
        when(workOrderRepository.findDetailedById(workOrder.getId())).thenReturn(Optional.of(workOrder));
        when(workOrderChangeRepository.findAllByWorkOrderIdOrderByOccurredAtAsc(workOrder.getId())).thenReturn(List.of(change));
        when(workOrderMapper.toWorkOrderChangeResponse(change)).thenReturn(expected);

        assertThat(workOrderService.getHistory(workOrder.getId())).containsExactly(expected);
    }

    /** Rejects history lookup when the parent order does not exist. */
    @Test
    void rejectsHistoryLookupForMissingOrder() {
        UUID id = UUID.randomUUID();
        when(workOrderRepository.findDetailedById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> workOrderService.getHistory(id)).isInstanceOf(ResourceNotFoundException.class);
    }

    /** Builds an order with one assigned technician for service use-case tests. */
    private WorkOrder assignedOrder() {
        WorkOrder workOrder = new WorkOrder("Pump", "Inspect impeller");
        workOrder.assign(new Technician("Morgan", "morgan-" + UUID.randomUUID() + "@example.test"), "dispatcher");
        return workOrder;
    }

    /** Builds a deterministic response DTO from the current entity state. */
    private WorkOrderResponse response(WorkOrder workOrder) {
        List<TechnicianResponse> technicians = workOrder.getAssignments().stream()
                .map(a -> new TechnicianResponse(a.getTechnician().getId(), a.getTechnician().getName(),
                        a.getTechnician().getEmail(), a.getTechnician().isActive(), a.getTechnician().getCreatedAt()))
                .toList();
        return new WorkOrderResponse(workOrder.getId(), workOrder.getTitle(), workOrder.getDescription(),
                workOrder.getStatus(), workOrder.getVersion(), workOrder.getCreatedAt(), workOrder.getUpdatedAt(), technicians);
    }
}
