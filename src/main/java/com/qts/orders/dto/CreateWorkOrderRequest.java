package com.qts.orders.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Validated work-order creation payload. */
public record CreateWorkOrderRequest(@NotBlank @Size(max = 200)
    String title, @NotBlank @Size(max = 10000)
String description) { }
