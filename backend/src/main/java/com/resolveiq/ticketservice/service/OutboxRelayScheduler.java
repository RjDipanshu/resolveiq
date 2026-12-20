package com.resolveiq.ticketservice.service;

import com.resolveiq.ticketservice.config.RabbitMqConfig;
import com.resolveiq.ticketservice.entity.OutboxEvent;
import com.resolveiq.ticketservice.repository.OutboxEventRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Component
public class OutboxRelayScheduler {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelayScheduler.class);
    private final OutboxEventRepository outboxRepository;
    private final RabbitTemplate rabbitTemplate;

    public OutboxRelayScheduler(OutboxEventRepository outboxRepository, RabbitTemplate rabbitTemplate) {
        this.outboxRepository = outboxRepository;
        this.rabbitTemplate = rabbitTemplate;
    }

    @Scheduled(fixedDelay = 5000)
    @Transactional
    public void publishPendingEvents() {
        List<OutboxEvent> pending = outboxRepository.findTop20ByStatusOrderByCreatedAtAsc("PENDING");
        for (OutboxEvent event : pending) {
            try {
                String routingKey = switch (event.getEventType()) {
                    case "TICKET_CREATED" -> RabbitMqConfig.TRIAGE_ROUTING_KEY;
                    case "SEND_EMAIL" -> RabbitMqConfig.EMAIL_ROUTING_KEY;
                    default -> throw new IllegalArgumentException("Unknown outbox event type: " + event.getEventType());
                };

                rabbitTemplate.convertAndSend(RabbitMqConfig.EXCHANGE, routingKey, event.getPayload());
                event.setStatus("PROCESSED");
                outboxRepository.save(event);
            } catch (Exception ex) {
                log.error("Failed to publish outbox event #{}: {}", event.getId(), ex.getMessage());
                break; // Stop batch if broker is down; retry on next poll
            }
        }
    }
}
