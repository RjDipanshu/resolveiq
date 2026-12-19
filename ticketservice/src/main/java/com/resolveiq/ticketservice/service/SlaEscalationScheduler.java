package com.resolveiq.ticketservice.service;

import com.resolveiq.ticketservice.entity.*;
import com.resolveiq.ticketservice.repository.TicketAuditLogRepository;
import com.resolveiq.ticketservice.repository.TicketRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Component
public class SlaEscalationScheduler {

    private static final Logger log = LoggerFactory.getLogger(SlaEscalationScheduler.class);
    private final TicketRepository ticketRepository;
    private final TicketAuditLogRepository auditLogRepository;

    public SlaEscalationScheduler(TicketRepository ticketRepository, TicketAuditLogRepository auditLogRepository) {
        this.ticketRepository = ticketRepository;
        this.auditLogRepository = auditLogRepository;
    }

    @Scheduled(fixedRate = 60000) // Runs every 60 seconds
    @Transactional
    public void escalateBreachedTickets() {
        List<Ticket> overdueTickets = ticketRepository.findBySlaBreachedFalseAndStatusInAndSlaDueAtBefore(
                List.of(TicketStatus.OPEN, TicketStatus.IN_PROGRESS),
                LocalDateTime.now()
        );

        for (Ticket ticket : overdueTickets) {
            TicketPriority oldPriority = ticket.getPriority();
            ticket.setSlaBreached(true);
            ticket.setPriority(TicketPriority.CRITICAL);
            ticketRepository.save(ticket);

            auditLogRepository.save(TicketAuditLog.builder()
                    .ticketId(ticket.getId())
                    .action("SLA_BREACHED")
                    .oldValue(oldPriority.name())
                    .newValue("CRITICAL")
                    .performedBy("SLA_ENGINE")
                    .build());

            log.warn("SLA breached for ticket #{}. Escalated {} -> CRITICAL", ticket.getId(), oldPriority);
        }
    }
}
