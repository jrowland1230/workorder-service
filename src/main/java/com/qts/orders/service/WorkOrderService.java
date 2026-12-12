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
    /** Assigns another technician using the supplied optimistic-lock version and authenticated actor.
     * @param workOrderId work-order UUID
     * @param request validated assignment and expected version
     * @param actor authenticated principal name, or the explicit anonymous actor until JWT is configured
     * @return updated work order, including its incremented version
     */
    WorkOrderResponse assignTechnician(UUID workOrderId, AssignTechnicianRequest request, String actor);
    /** Removes a technician before work begins using the supplied version and authenticated actor.
     * @param workOrderId work-order UUID
     * @param request validated unassignment and expected version
     * @param actor authenticated principal name, or the explicit anonymous actor until JWT is configured
     * @return updated work order, including its incremented version
     */
    WorkOrderResponse unassignTechnician(UUID workOrderId, UnassignTechnicianRequest request, String actor);
    /** Advances or cancels a work order when the technician and transition are valid, recording the authenticated actor.
     * @param workOrderId work-order UUID
     * @param request validated stage, acting technician and expected version
     * @param actor authenticated principal name, or the explicit anonymous actor until JWT is configured
     * @return updated work order, including its incremented version
     */
    WorkOrderResponse updateStatus(UUID workOrderId, UpdateWorkOrderStatusRequest request, String actor);
    /** Returns an immutable chronological audit trail. */
    List<WorkOrderChangeResponse> getHistory(UUID workOrderId);
}
