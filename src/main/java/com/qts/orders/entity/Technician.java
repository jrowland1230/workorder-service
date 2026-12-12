package com.qts.orders.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/** A technician who may be assigned to many work orders. */
@Entity
@Table(name = "technicians")
public class Technician {
    @Id
    private UUID id;

    @Column(nullable = false, length = 200)
    private String name;

    @Column(nullable = false, length = 320)
    private String email;

    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    /** Required by JPA when materializing technician rows. */
    protected Technician() { }

    /** Creates a technician from validated profile data. */
    public Technician(String name, String email) {
        this.id = UUID.randomUUID();
        this.name = name;
        this.email = email;
    }

    /** Returns the UUID identifier. */
    public UUID getId() { return id; }
    /** Returns the display name. */
    public String getName() { return name; }
    /** Returns the unique email. */
    public String getEmail() { return email; }
    /** Returns whether the technician can receive assignments. */
    public boolean isActive() { return active; }
    /** Returns the creation instant. */
    public Instant getCreatedAt() { return createdAt; }
}
