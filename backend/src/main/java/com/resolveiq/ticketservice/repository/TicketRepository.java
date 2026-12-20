package com.resolveiq.ticketservice.repository;

import com.resolveiq.ticketservice.entity.Ticket;
import com.resolveiq.ticketservice.entity.TicketPriority;
import com.resolveiq.ticketservice.entity.TicketStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface TicketRepository extends JpaRepository<Ticket, Long> {

    Optional<Ticket> findByIdempotencyKey(String idempotencyKey);

    List<Ticket> findBySlaBreachedFalseAndStatusInAndSlaDueAtBefore(
            List<TicketStatus> activeStatuses, LocalDateTime now);

    @Query("""
        SELECT t FROM Ticket t
        WHERE (:status IS NULL OR t.status = :status)
          AND (:priority IS NULL OR t.priority = :priority)
    """)
    Page<Ticket> findAllWithFilters(
            @Param("status") TicketStatus status,
            @Param("priority") TicketPriority priority,
            Pageable pageable
    );

    @Query("""
        SELECT t FROM Ticket t
        WHERE LOWER(t.createdBy) = LOWER(:createdBy)
          AND (:status IS NULL OR t.status = :status)
          AND (:priority IS NULL OR t.priority = :priority)
    """)
    Page<Ticket> findByCreatedByWithFilters(
            @Param("status") TicketStatus status,
            @Param("priority") TicketPriority priority,
            @Param("createdBy") String createdBy,
            Pageable pageable
    );
}
