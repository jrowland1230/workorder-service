package com.qts.orders.entity;

import com.qts.orders.enums.WorkOrderChangeAction;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/** Immutable audit event written in the same transaction as its work-order change. */
@Entity
@Table(name = "work_order_changes")
public class WorkOrderChange {
    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    @Column(name = "work_order_id", nullable = false)
    private UUID workOrderId;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 40)
    private WorkOrderChangeAction action;
    @Column(name = "old_value") private String oldValue;
    @Column(name = "new_value") private String newValue;
    @Column(nullable = false, length = 200) private String actor;
    @Column(name = "occurred_at", nullable = false, updatable = false)
    private Instant occurredAt = Instant.now();

    /** Required by JPA when materializing audit rows. */
    protected WorkOrderChange() { }
    /** Creates an audit event for a business action. */
    public WorkOrderChange(UUID workOrderId, WorkOrderChangeAction action, String oldValue, String newValue, String actor) {
        this.workOrderId = workOrderId; this.action = action; this.oldValue = oldValue; this.newValue = newValue; this.actor = actor;
    }
    /** Returns the audit event UUID. */
    public UUID getId() { return id; }
    /** Returns the changed work order UUID. */
    public UUID getWorkOrderId() { return workOrderId; }
    /** Returns the event type. */
    public WorkOrderChangeAction getAction() { return action; }
    /** Returns the prior value when relevant. */
    public String getOldValue() { return oldValue; }
    /** Returns the resulting value when relevant. */
    public String getNewValue() { return newValue; }
    /** Returns the actor responsible for the change. */
    public String getActor() { return actor; }
    /** Returns the event instant. */
    public Instant getOccurredAt() { return occurredAt; }
}
