package com.resolveiq.ticketservice.dto;

import java.time.LocalDateTime;

public record CommentResponse(
        Long id,
        Long ticketId,
        String message,
        LocalDateTime createdAt
) {}
