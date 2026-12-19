package com.resolveiq.ticketservice.exception;

import com.resolveiq.ticketservice.entity.TicketStatus;

public class InvalidStatusTransitionException extends RuntimeException {
    public InvalidStatusTransitionException(TicketStatus current, TicketStatus target) {
        super("Invalid status transition from " + current + " to " + target);
    }
}
