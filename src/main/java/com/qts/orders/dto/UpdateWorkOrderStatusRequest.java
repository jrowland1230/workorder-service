package com.qts.orders.dto;

import com.qts.orders.enums.WorkOrderStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

import java.util.UUID;

/** Request to progress a work order with its optimistic-lock version and technician identity. */
public record UpdateWorkOrderStatusRequest(@NotNull WorkOrderStatus status,
                                           @NotNull UUID technicianId,
                                           @NotNull @PositiveOrZero Long version) { }
