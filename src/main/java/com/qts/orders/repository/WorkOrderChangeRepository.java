package com.qts.orders.repository;

import com.qts.orders.entity.WorkOrderChange;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

/** Persistence operations for immutable work-order history. */
public interface WorkOrderChangeRepository extends JpaRepository<WorkOrderChange, UUID> {
    /** Returns work-order changes in chronological order. */
    List<WorkOrderChange> findAllByWorkOrderIdOrderByOccurredAtAsc(UUID workOrderId);
}
