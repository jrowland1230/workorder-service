package com.qts.orders.repository;

import com.qts.orders.entity.Technician;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

/** Persistence operations for technician records. */
public interface TechnicianRepository extends JpaRepository<Technician, UUID> {
    /** Lists active technicians in stable display-name order. */
    List<Technician> findAllByActiveTrueOrderByNameAsc();
    /** Checks whether a technician email is already registered. */
    boolean existsByEmailIgnoreCase(String email);
}
