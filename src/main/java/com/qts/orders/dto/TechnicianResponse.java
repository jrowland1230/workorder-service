package com.qts.orders.dto;

import java.time.Instant;
import java.util.UUID;

/** Technician data exposed through the REST API. */
public record TechnicianResponse(UUID id, String name, String email, boolean active, Instant createdAt) { }
