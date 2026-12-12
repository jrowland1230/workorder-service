package com.qts.orders.dto;

import com.qts.orders.enums.WorkOrderChangeAction;

import java.time.Instant;
import java.util.UUID;

/** One immutable work-order audit event. */
public record WorkOrderChangeResponse(UUID id, UUID workOrderId, WorkOrderChangeAction action, String oldValue, String newValue, String actor, Instant occurredAt) { }
