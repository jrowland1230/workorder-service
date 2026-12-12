package com.qts.orders.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

import java.util.UUID;

/** Request to remove a technician before work starts, guarded by the current version. */
public record UnassignTechnicianRequest(@NotNull UUID technicianId, @NotNull @PositiveOrZero Long version) { }
