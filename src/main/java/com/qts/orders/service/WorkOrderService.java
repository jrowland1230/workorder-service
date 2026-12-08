package com.qts.orders.service;

import com.qts.orders.dto.AssignTechnicianRequest;
import com.qts.orders.dto.CreateWorkOrderRequest;
import com.qts.orders.dto.UnassignTechnicianRequest;
import com.qts.orders.dto.UpdateWorkOrderStatusRequest;
import com.qts.orders.dto.WorkOrderChangeResponse;
import com.qts.orders.dto.WorkOrderResponse;
import com.qts.orders.enums.WorkOrderStatus;
import java.util.List;
import java.util.UUID;

/** Application use cases for work-order lifecycle and history. */
public interface WorkOrderService {
    /** Creates an open work order and its initial audit record. */
    WorkOrderResponse createWorkOrder(CreateWorkOrderRequest request, String actor);
    /** Gets a work order with its assigned technicians or reports 404. */
    WorkOrderResponse getWorkOrder(UUID workOrderId);
    /** Searches using optional status, technician and free-text criteria. */
    List<WorkOrderResponse> searchWorkOrders(WorkOrderStatus status, UUID technicianId, String query);
    /** Assigns another technician using the supplied optimistic-lock version. */
    WorkOrderResponse assignTechnician(UUID workOrderId, AssignTechnicianRequest request);
    /** Removes a technician before work begins using the supplied version. */
    WorkOrderResponse unassignTechnician(UUID workOrderId, UnassignTechnicianRequest request);
    /** Advances or cancels a work order when the technician and transition are valid. */
    WorkOrderResponse updateStatus(UUID workOrderId, UpdateWorkOrderStatusRequest request);
    /** Returns an immutable chronological audit trail. */
    List<WorkOrderChangeResponse> getHistory(UUID workOrderId);
}
