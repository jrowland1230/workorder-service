package com.qts.orders.service;

import com.qts.orders.dto.AssignTechnicianRequest;
import com.qts.orders.dto.CreateWorkOrderRequest;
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
import io.micrometer.observation.annotation.Observed;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/** Implements work-order use cases with atomic audit recording and optimistic concurrency. */
@Service
public class WorkOrderServiceImpl implements WorkOrderService {
    private final WorkOrderRepository workOrderRepository;
    private final TechnicianRepository technicianRepository;
    private final WorkOrderChangeRepository workOrderChangeRepository;
    private final WorkOrderMapper workOrderMapper;

    /** Injects persistence and mapping collaborators. */
    public WorkOrderServiceImpl(WorkOrderRepository workOrderRepository,
                                TechnicianRepository technicianRepository,
                                WorkOrderChangeRepository workOrderChangeRepository,
                                WorkOrderMapper workOrderMapper) {
        this.workOrderRepository = workOrderRepository;
        this.technicianRepository = technicianRepository;
        this.workOrderChangeRepository = workOrderChangeRepository;
        this.workOrderMapper = workOrderMapper;
    }

    /** Creates an OPEN work order and records its creation atomically. */
    @Override @Observed(name = "workorder.service.create", contextualName = "workOrderCreate")
    @Transactional
    public WorkOrderResponse createWorkOrder(CreateWorkOrderRequest request, String actor) {
        WorkOrder workOrder = workOrderRepository.saveAndFlush(workOrderMapper.toWorkOrder(request));
        recordChange(workOrder, WorkOrderChangeAction.CREATED, null, "OPEN", actor);
        return workOrderMapper.toWorkOrderResponse(workOrder);
    }

    /** Loads a work order and assignments or reports 404. */
    @Override @Observed(name = "workorder.service.get", contextualName = "workOrderGet")
    @Transactional(readOnly = true)
    public WorkOrderResponse getWorkOrder(UUID workOrderId) { return workOrderMapper.toWorkOrderResponse(findWorkOrder(workOrderId)); }

    /** Finds orders by optional stage, assigned technician and text contained in title or description. */
    @Override @Observed(name = "workorder.service.search", contextualName = "workOrderSearch")
    @Transactional(readOnly = true)
    public List<WorkOrderResponse> searchWorkOrders(WorkOrderStatus status, UUID technicianId, String query) {
        // Bind an empty VARCHAR rather than NULL so PostgreSQL does not infer a binary type in the LIKE expression.
        String normalizedQuery = query == null || query.isBlank() ? "" : query.trim();
        return workOrderRepository.search(status, technicianId, normalizedQuery).stream().map(workOrderMapper::toWorkOrderResponse).toList();
    }

    /** Assigns an active technician, validates the expected version and records the event atomically. */
    @Override @Observed(name = "workorder.service.assign", contextualName = "workOrderAssignTechnician")
    @Transactional
    public WorkOrderResponse assignTechnician(UUID workOrderId, AssignTechnicianRequest request, String actor) {
        WorkOrder workOrder = findWorkOrder(workOrderId);
        checkVersion(workOrder, request.version());
        Technician technician = findActiveTechnician(request.technicianId());
        try {
            workOrder.assign(technician, actor);
        } catch (IllegalArgumentException | IllegalStateException exception) {
            throw new BusinessConflictException(exception.getMessage());
        }
        workOrderRepository.saveAndFlush(workOrder);
        recordChange(workOrder, WorkOrderChangeAction.TECHNICIAN_ASSIGNED, null, technician.getId().toString(), actor);
        return workOrderMapper.toWorkOrderResponse(workOrder);
    }

    /** Removes an assignment only before work starts, updates the stage if it becomes unassigned, and audits it. */
    @Override @Observed(name = "workorder.service.unassign", contextualName = "workOrderUnassignTechnician")
    @Transactional
    public WorkOrderResponse unassignTechnician(UUID workOrderId, UnassignTechnicianRequest request, String actor) {
        WorkOrder workOrder = findWorkOrder(workOrderId);
        checkVersion(workOrder, request.version());
        Technician technician = technicianRepository.findById(request.technicianId())
                .orElseThrow(() -> new ResourceNotFoundException("Technician not found: " + request.technicianId()));
        try {
            workOrder.unassign(technician);
        } catch (IllegalArgumentException | IllegalStateException exception) {
            throw new BusinessConflictException(exception.getMessage());
        }
        workOrderRepository.saveAndFlush(workOrder);
        recordChange(workOrder, WorkOrderChangeAction.TECHNICIAN_REMOVED, technician.getId().toString(), workOrder.getStatus().name(), actor);
        return workOrderMapper.toWorkOrderResponse(workOrder);
    }

    /** Applies the supported stage transition only when the requesting technician is assigned. */
    @Override @Observed(name = "workorder.service.status", contextualName = "workOrderUpdateStatus")
    @Transactional
    public WorkOrderResponse updateStatus(UUID workOrderId, UpdateWorkOrderStatusRequest request, String actor) {
        WorkOrder workOrder = findWorkOrder(workOrderId);
        checkVersion(workOrder, request.version());
        boolean assigned = workOrder.getAssignments().stream().anyMatch(a -> a.getTechnician().getId().equals(request.technicianId()));
        if (!assigned) throw new BusinessConflictException("Only an assigned technician can update this work order");
        WorkOrderStatus previous = workOrder.getStatus();
        if (!isAllowedTransition(previous, request.status())) throw new BusinessConflictException("Unsupported work-order status transition: " + previous + " -> " + request.status());
        workOrder.changeStatus(request.status());
        workOrderRepository.saveAndFlush(workOrder);
        recordChange(workOrder, WorkOrderChangeAction.STATUS_CHANGED, previous.name(), request.status().name(), actor);
        return workOrderMapper.toWorkOrderResponse(workOrder);
    }

    /** Verifies the work order exists, then returns history chronologically. */
    @Override @Observed(name = "workorder.service.history", contextualName = "workOrderHistory")
    @Transactional(readOnly = true)
    public List<WorkOrderChangeResponse> getHistory(UUID workOrderId) {
        findWorkOrder(workOrderId);
        return workOrderChangeRepository.findAllByWorkOrderIdOrderByOccurredAtAsc(workOrderId).stream().map(workOrderMapper::toWorkOrderChangeResponse).toList();
    }

    /** Loads the parent and assigned technicians within the current transaction. */
    private WorkOrder findWorkOrder(UUID workOrderId) {
        return workOrderRepository.findDetailedById(workOrderId).orElseThrow(() -> new ResourceNotFoundException("Work order not found: " + workOrderId));
    }

    /** Loads a technician and rejects inactive accounts for new assignments. */
    private Technician findActiveTechnician(UUID technicianId) {
        Technician technician = technicianRepository.findById(technicianId).orElseThrow(() -> new ResourceNotFoundException("Technician not found: " + technicianId));
        if (!technician.isActive()) throw new BusinessConflictException("Inactive technicians cannot be assigned");
        return technician;
    }

    /** Rejects a stale client version before mutation; the JPA @Version check covers races after this read. */
    private void checkVersion(WorkOrder workOrder, long expectedVersion) {
        if (workOrder.getVersion() != expectedVersion) throw new BusinessConflictException("Work order version is stale; reload and retry");
    }

    /** Encodes the allowed lifecycle state machine. */
    private boolean isAllowedTransition(WorkOrderStatus current, WorkOrderStatus next) {
        return switch (current) {
            case OPEN, COMPLETED, CANCELLED -> false;
            case ASSIGNED -> next == WorkOrderStatus.IN_PROGRESS || next == WorkOrderStatus.CANCELLED;
            case IN_PROGRESS -> next == WorkOrderStatus.COMPLETED || next == WorkOrderStatus.CANCELLED;
        };
    }

    /** Persists an audit event in the same transaction as the corresponding domain mutation. */
    private void recordChange(WorkOrder workOrder, WorkOrderChangeAction action, String oldValue, String newValue, String actor) {
        workOrderChangeRepository.save(new WorkOrderChange(workOrder.getId(), action, oldValue, newValue, actor));
    }
}
