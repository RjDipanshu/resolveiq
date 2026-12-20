package com.resolveiq.ticketservice.event;

import com.resolveiq.ticketservice.config.RabbitMqConfig;
import com.resolveiq.ticketservice.service.EmailService;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

@Component
public class EmailNotificationConsumer {

    private final ObjectMapper objectMapper;
    private final EmailService emailService;

    public EmailNotificationConsumer(ObjectMapper objectMapper, EmailService emailService) {
        this.objectMapper = objectMapper;
        this.emailService = emailService;
    }

    @RabbitListener(queues = RabbitMqConfig.EMAIL_QUEUE)
    public void handleEmailEvent(String rawPayload) throws Exception {
        EmailNotificationEvent event = objectMapper.readValue(rawPayload, EmailNotificationEvent.class);
        emailService.sendTicketEmail(event);
    }
}
