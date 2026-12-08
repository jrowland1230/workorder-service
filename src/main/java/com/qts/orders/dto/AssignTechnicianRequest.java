package com.qts.orders.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.util.UUID;

/** Request to assign another technician using the expected work-order version. */
public record AssignTechnicianRequest(@NotNull UUID technicianId, @NotBlank @Size(max = 200) String actor, @NotNull @PositiveOrZero Long version) { }
