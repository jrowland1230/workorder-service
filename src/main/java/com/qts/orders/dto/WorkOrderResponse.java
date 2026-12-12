package com.qts.orders.dto;

import com.qts.orders.enums.WorkOrderStatus;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Work-order API representation, including all assigned technicians and its concurrency version. */
public record WorkOrderResponse(UUID id, String title, String description,
    WorkOrderStatus status,
    long version,
    Instant createdAt,
    Instant updatedAt,
    List<TechnicianResponse> technicians) { }
