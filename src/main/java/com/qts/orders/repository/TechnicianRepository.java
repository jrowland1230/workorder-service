package com.qts.orders.repository;

import com.qts.orders.entity.Technician;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Persistence operations for technician records. */
public interface TechnicianRepository extends JpaRepository<Technician, UUID> {
    /** Lists active technicians in stable display-name order. */
    List<Technician> findAllByActiveTrueOrderByNameAsc();
    /** Checks whether a technician email is already registered. */
    boolean existsByEmailIgnoreCase(String email);
}
