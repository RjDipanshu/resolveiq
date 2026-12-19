package com.resolveiq.ticketservice.dto;

import com.resolveiq.ticketservice.entity.TicketPriority;

public record AiTriageResult(
        String category,
        TicketPriority priority,
        String sentiment,
        String suggestedReply
) {}
