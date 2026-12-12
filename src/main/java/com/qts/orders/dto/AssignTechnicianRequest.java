package com.qts.orders.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

import java.util.UUID;

/** Request to assign another technician using the expected work-order version. */
public record AssignTechnicianRequest(@NotNull UUID technicianId, @NotNull @PositiveOrZero Long version) { }
