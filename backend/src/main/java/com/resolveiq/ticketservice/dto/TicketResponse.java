package com.resolveiq.ticketservice.dto;

import com.resolveiq.ticketservice.entity.TicketPriority;
import com.resolveiq.ticketservice.entity.TicketStatus;
import com.resolveiq.ticketservice.entity.TriageStatus;
import java.time.LocalDateTime;

public record TicketResponse(
        Long id,
        String title,
        String description,
        TicketStatus status,
        TicketPriority priority,
        String assignedTo,
        Long version,
        TriageStatus triageStatus,
        String aiCategory,
        String aiSentiment,
        String aiSuggestedReply,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {}
