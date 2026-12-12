package com.qts.orders.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

/** Composite key for the many-to-many work-order assignment relation. */
@Embeddable
public class WorkOrderAssignmentId implements Serializable {
    @Column(name = "work_order_id")
    private UUID workOrderId;
    @Column(name = "technician_id")
    private UUID technicianId;

    /** Required by JPA when materializing composite identifiers. */
    protected WorkOrderAssignmentId() { }
    /** Creates a key from the participating UUIDs. */
    public WorkOrderAssignmentId(UUID workOrderId, UUID technicianId) { this.workOrderId = workOrderId; this.technicianId = technicianId; }
    /** Returns the work order part of the key. */
    public UUID getWorkOrderId() { return workOrderId; }
    /** Returns the technician part of the key. */
    public UUID getTechnicianId() { return technicianId; }
    /** Compares both UUID components. */
    @Override public boolean equals(Object other) { return other instanceof WorkOrderAssignmentId that && Objects.equals(workOrderId, that.workOrderId) && Objects.equals(technicianId, that.technicianId); }
    /** Hashes both UUID components. */
    @Override public int hashCode() { return Objects.hash(workOrderId, technicianId); }
}
