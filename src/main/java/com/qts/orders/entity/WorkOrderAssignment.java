package com.qts.orders.entity;

import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.Table;

import java.time.Instant;

/** Assignment linking one technician to one work order, with assignment metadata. */
@Entity
@Table(name = "work_order_assignments")
public class WorkOrderAssignment {
    @EmbeddedId
    private WorkOrderAssignmentId id;

    @MapsId("workOrderId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "work_order_id", nullable = false)
    private WorkOrder workOrder;

    @MapsId("technicianId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "technician_id", nullable = false)
    private Technician technician;

    private Instant assignedAt = Instant.now();
    private String assignedBy;

    /** Required by JPA when materializing assignment rows. */
    protected WorkOrderAssignment() { }

    /** Creates an assignment and captures who assigned it. */
    public WorkOrderAssignment(WorkOrder workOrder, Technician technician, String assignedBy) {
        this.workOrder = workOrder;
        this.technician = technician;
        this.id = new WorkOrderAssignmentId(workOrder.getId(), technician.getId());
        this.assignedBy = assignedBy;
    }

    /** Returns the assigned technician. */
    public Technician getTechnician() { return technician; }
    /** Returns the assignment instant. */
    public Instant getAssignedAt() { return assignedAt; }
    /** Returns the assigning actor. */
    public String getAssignedBy() { return assignedBy; }
}
