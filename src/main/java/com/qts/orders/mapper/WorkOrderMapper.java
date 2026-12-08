package com.qts.orders.mapper;

import com.qts.orders.dto.CreateTechnicianRequest;
import com.qts.orders.dto.CreateWorkOrderRequest;
import com.qts.orders.dto.TechnicianResponse;
import com.qts.orders.dto.WorkOrderChangeResponse;
import com.qts.orders.dto.WorkOrderResponse;
import com.qts.orders.entity.Technician;
import com.qts.orders.entity.WorkOrder;
import com.qts.orders.entity.WorkOrderAssignment;
import com.qts.orders.entity.WorkOrderChange;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

/** Converts validated API DTOs to/from persistence entities. */
@Mapper(componentModel = "spring")
public interface WorkOrderMapper {
    /** Converts a work-order creation request to an open work-order entity. */
    @org.mapstruct.Mapping(target = "assignments", ignore = true)
    WorkOrder toWorkOrder(CreateWorkOrderRequest request);
    /** Converts technician creation data to an entity. */
    Technician toTechnician(CreateTechnicianRequest request);
    /** Converts a technician to its API representation. */
    TechnicianResponse toTechnicianResponse(Technician technician);
    /** Converts one assignment to the response for its technician. */
    default TechnicianResponse toTechnicianResponse(WorkOrderAssignment assignment) { return toTechnicianResponse(assignment.getTechnician()); }
    /** Converts a work order with loaded assignments to its API representation. */
    @Mapping(target = "technicians", source = "assignments")
    WorkOrderResponse toWorkOrderResponse(WorkOrder workOrder);
    /** Converts an audit entity to its API representation. */
    WorkOrderChangeResponse toWorkOrderChangeResponse(WorkOrderChange workOrderChange);
}
