package com.resolveiq.ticketservice.event;

import com.resolveiq.ticketservice.config.RabbitMqConfig;
import com.resolveiq.ticketservice.dto.AiTriageResult;
import com.resolveiq.ticketservice.entity.Ticket;
import com.resolveiq.ticketservice.entity.TicketAuditLog;
import com.resolveiq.ticketservice.entity.TriageStatus;
import com.resolveiq.ticketservice.repository.TicketAuditLogRepository;
import com.resolveiq.ticketservice.repository.TicketRepository;
import com.resolveiq.ticketservice.service.AiTriageService;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

@Component
public class TicketTriageConsumer {

    private final ObjectMapper objectMapper;
    private final AiTriageService aiTriageService;
    private final TicketRepository ticketRepository;
    private final TicketAuditLogRepository auditLogRepository;

    public TicketTriageConsumer(ObjectMapper objectMapper,
                                AiTriageService aiTriageService,
                                TicketRepository ticketRepository,
                                TicketAuditLogRepository auditLogRepository) {
        this.objectMapper = objectMapper;
        this.aiTriageService = aiTriageService;
        this.ticketRepository = ticketRepository;
        this.auditLogRepository = auditLogRepository;
    }

    @RabbitListener(queues = RabbitMqConfig.TRIAGE_QUEUE)
    @Transactional
    public void consumeTriageEvent(String rawPayload) throws Exception {
        TicketCreatedEvent event = objectMapper.readValue(rawPayload, TicketCreatedEvent.class);
        Ticket ticket = ticketRepository.findById(event.ticketId()).orElse(null);
        if (ticket == null || ticket.getTriageStatus() != TriageStatus.PENDING) {
            return; // Idempotent consumer guard
        }

        AiTriageResult result = aiTriageService.analyzeTicket(event.title(), event.description());
        boolean isFallback = result.suggestedReply().startsWith("Thank you for contacting support.");

        ticket.setAiCategory(result.category());
        ticket.setPriority(result.priority());
        ticket.setAiSentiment(result.sentiment());
        ticket.setAiSuggestedReply(result.suggestedReply());
        ticket.setTriageStatus(isFallback ? TriageStatus.FALLBACK : TriageStatus.COMPLETED);
        ticketRepository.save(ticket);

        auditLogRepository.save(TicketAuditLog.builder()
                .ticketId(ticket.getId())
                .action(isFallback ? "AI_TRIAGE_FALLBACK" : "AI_TRIAGED")
                .oldValue("PENDING")
                .newValue(result.category() + " / " + result.priority())
                .performedBy("AI_TRIAGE_WORKER")
                .build());
    }
}
