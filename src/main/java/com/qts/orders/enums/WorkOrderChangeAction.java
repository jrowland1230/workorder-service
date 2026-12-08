package com.qts.orders.enums;

/** Auditable business events recorded for a work order. */
public enum WorkOrderChangeAction {
    CREATED,
    TECHNICIAN_ASSIGNED,
    TECHNICIAN_REMOVED,
    STATUS_CHANGED,
    DETAILS_UPDATED
}
