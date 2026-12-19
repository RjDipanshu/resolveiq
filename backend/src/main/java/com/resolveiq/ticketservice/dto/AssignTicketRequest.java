package com.resolveiq.ticketservice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record AssignTicketRequest(
        @NotBlank(message = "Agent ID is required") String agentId,
        @NotNull(message = "Expected version is required for concurrency control") Long expectedVersion
) {}
