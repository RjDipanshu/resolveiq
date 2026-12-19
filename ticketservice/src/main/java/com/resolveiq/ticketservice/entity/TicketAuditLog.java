package com.resolveiq.ticketservice.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "ticket_audit_logs", indexes = @Index(name = "idx_audit_ticket_id", columnList = "ticketId"))
@Getter @NoArgsConstructor @AllArgsConstructor @Builder
public class TicketAuditLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, updatable = false)
    private Long ticketId;

    @Column(nullable = false, updatable = false)
    private String action; // CREATED, STATUS_CHANGED, ASSIGNED

    @Column(updatable = false)
    private String oldValue;

    @Column(updatable = false)
    private String newValue;

    @Column(nullable = false, updatable = false)
    private String performedBy;

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        this.createdAt = LocalDateTime.now();
    }
}
