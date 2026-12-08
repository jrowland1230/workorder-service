package com.qts.orders.repository;

import com.qts.orders.entity.WorkOrder;
import com.qts.orders.enums.WorkOrderStatus;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Persistence operations and business-criteria search for work orders. */
public interface WorkOrderRepository extends JpaRepository<WorkOrder, UUID> {
    /** Loads a work order and its technician assignments within the service transaction. */
    @EntityGraph(attributePaths = {"assignments", "assignments.technician"})
    @Query("select distinct w from WorkOrder w where w.id = :id")
    Optional<WorkOrder> findDetailedById(@Param("id") UUID id);

    /** Searches by optional lifecycle, assigned technician and text criteria. */
    @EntityGraph(attributePaths = {"assignments", "assignments.technician"})
    @Query("select distinct w from WorkOrder w left join w.assignments a where " +
            "(:status is null or w.status = :status) and " +
            "(:technicianId is null or a.technician.id = :technicianId) and " +
            "(:query is null or lower(w.title) like lower(concat('%', :query, '%')) or lower(w.description) like lower(concat('%', :query, '%'))) " +
            "order by w.createdAt desc")
    List<WorkOrder> search(@Param("status") WorkOrderStatus status, @Param("technicianId") UUID technicianId, @Param("query") String query);
}
