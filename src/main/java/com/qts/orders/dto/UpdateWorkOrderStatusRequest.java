package com.qts.orders.dto;

import com.qts.orders.enums.WorkOrderStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.util.UUID;

/** Request to progress a work order with optimistic-lock and actor information. */
public record UpdateWorkOrderStatusRequest(@NotNull WorkOrderStatus status, @NotNull UUID technicianId, @NotBlank @Size(max = 200) String actor, @NotNull @PositiveOrZero Long version) { }
