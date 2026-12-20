package com.resolveiq.ticketservice.service;

import com.resolveiq.ticketservice.entity.*;
import com.resolveiq.ticketservice.event.EmailNotificationEvent;
import com.resolveiq.ticketservice.repository.OutboxEventRepository;
import com.resolveiq.ticketservice.repository.TicketAuditLogRepository;
import com.resolveiq.ticketservice.repository.TicketRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDateTime;
import java.util.List;

@Component
public class SlaEscalationScheduler {

    private static final Logger log = LoggerFactory.getLogger(SlaEscalationScheduler.class);
    private final TicketRepository ticketRepository;
    private final TicketAuditLogRepository auditLogRepository;
    private final OutboxEventRepository outboxEventRepository;
    private final ObjectMapper objectMapper;

    public SlaEscalationScheduler(
            TicketRepository ticketRepository,
            TicketAuditLogRepository auditLogRepository,
            OutboxEventRepository outboxEventRepository,
            ObjectMapper objectMapper) {
        this.ticketRepository = ticketRepository;
        this.auditLogRepository = auditLogRepository;
        this.outboxEventRepository = outboxEventRepository;
        this.objectMapper = objectMapper;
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

            String recipient = (ticket.getAssignedTo() != null && !ticket.getAssignedTo().isBlank())
                    ? ticket.getAssignedTo()
                    : "admin@resolveiq.com";
            String payload = objectMapper.writeValueAsString(new EmailNotificationEvent(
                    recipient,
                    "[ResolveIQ #" + ticket.getId() + "] SLA Breached: " + ticket.getTitle(),
                    "SLA deadline breached — escalated to CRITICAL",
                    "Ticket #" + ticket.getId() + " exceeded its SLA deadline (" + ticket.getSlaDueAt() + ") and was escalated from " + oldPriority + " to CRITICAL.",
                    ticket.getId()
            ));
            outboxEventRepository.save(OutboxEvent.builder()
                    .eventType("SEND_EMAIL")
                    .payload(payload)
                    .status("PENDING")
                    .build());

            log.warn("SLA breached for ticket #{}. Escalated {} -> CRITICAL", ticket.getId(), oldPriority);
        }
    }
}
