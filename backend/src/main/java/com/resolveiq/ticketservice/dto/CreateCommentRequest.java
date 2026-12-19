package com.resolveiq.ticketservice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateCommentRequest(
        @NotBlank(message = "Comment message cannot be blank")
        @Size(min = 2, max = 1000, message = "Comment must be between 2 and 1000 characters")
        String message
) {}
