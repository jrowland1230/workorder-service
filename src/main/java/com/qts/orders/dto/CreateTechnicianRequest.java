package com.qts.orders.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Validated technician creation payload. */
public record CreateTechnicianRequest(@NotBlank @Size(max = 200) String name, @NotBlank @Email @Size(max = 320) String email) { }
