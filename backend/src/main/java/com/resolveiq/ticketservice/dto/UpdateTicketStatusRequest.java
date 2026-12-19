package com.resolveiq.ticketservice.dto;

import com.resolveiq.ticketservice.entity.TicketStatus;
import jakarta.validation.constraints.NotNull;

public record UpdateTicketStatusRequest(
        @NotNull(message = "Status is required") TicketStatus status
) {}
