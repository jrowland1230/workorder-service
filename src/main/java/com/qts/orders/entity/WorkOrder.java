package com.qts.orders.entity;

import com.qts.orders.enums.WorkOrderStatus;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Maintenance or repair request with an optimistic-lock version. */
@Entity
@Table(name = "work_orders")
public class WorkOrder {
    @Id
    private UUID id;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(nullable = false, columnDefinition = "text")
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private WorkOrderStatus status = WorkOrderStatus.OPEN;

    @Version
    @Column(nullable = false)
    private Long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    @OneToMany(mappedBy = "workOrder", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    private List<WorkOrderAssignment> assignments = new ArrayList<>();

    /** Required by JPA when materializing work-order rows. */
    protected WorkOrder() { }

    /** Creates an open work order from validated details. */
    public WorkOrder(String title, String description) {
        this.id = UUID.randomUUID();
        this.title = title;
        this.description = description;
    }

    /** Adds an assignment and updates the stage when the first technician is assigned. */
    public void assign(Technician technician, String actor) {
        if (status != WorkOrderStatus.OPEN && status != WorkOrderStatus.ASSIGNED) {
            throw new IllegalStateException("Technicians can only be assigned before work starts");
        }
        if (assignments.stream().anyMatch(a -> a.getTechnician().getId().equals(technician.getId()))) {
            throw new IllegalArgumentException("Technician is already assigned to this work order");
        }
        assignments.add(new WorkOrderAssignment(this, technician, actor));
        if (status == WorkOrderStatus.OPEN) status = WorkOrderStatus.ASSIGNED;
        touch();
    }

    /** Removes an assignment while work has not started. */
    public void unassign(Technician technician) {
        if (status != WorkOrderStatus.OPEN && status != WorkOrderStatus.ASSIGNED) {
            throw new IllegalStateException("Technicians cannot be removed after work has started");
        }
        boolean removed = assignments.removeIf(a -> a.getTechnician().getId().equals(technician.getId()));
        if (!removed) throw new IllegalArgumentException("Technician is not assigned to this work order");
        if (assignments.isEmpty()) status = WorkOrderStatus.OPEN;
        touch();
    }

    /** Applies a validated lifecycle transition and updates its modification instant. */
    public void changeStatus(WorkOrderStatus nextStatus) {
        status = nextStatus;
        touch();
    }

    /** Updates the modification instant so assignment changes also increment the version. */
    public void touch() {
        Instant now = Instant.now();
        // A monotonic timestamp guarantees a dirty scalar update, so Hibernate increments @Version for assignment changes too.
        updatedAt = now.isAfter(updatedAt) ? now : updatedAt.plusNanos(1_000);
    }

    /** Returns the work order UUID. */
    public UUID getId() { return id; }
    /** Returns the short work description. */
    public String getTitle() { return title; }
    /** Returns maintenance or repair details. */
    public String getDescription() { return description; }
    /** Returns the current lifecycle stage. */
    public WorkOrderStatus getStatus() { return status; }
    /** Returns the optimistic-lock version. */
    public long getVersion() { return version == null ? 0L : version; }
    /** Returns the creation instant. */
    public Instant getCreatedAt() { return createdAt; }
    /** Returns the last modification instant. */
    public Instant getUpdatedAt() { return updatedAt; }
    /** Returns current assignments for mapping within a transaction. */
    public List<WorkOrderAssignment> getAssignments() { return assignments; }
}
