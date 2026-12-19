package com.resolveiq.ticketservice.entity;

import java.util.Set;

public enum TicketStatus {
    OPEN,
    IN_PROGRESS,
    RESOLVED,
    CLOSED;

    public boolean canTransitionTo(TicketStatus next) {
        return switch (this) {
            case OPEN -> Set.of(IN_PROGRESS, CLOSED).contains(next);
            case IN_PROGRESS -> Set.of(RESOLVED, OPEN).contains(next);
            case RESOLVED -> Set.of(CLOSED, IN_PROGRESS).contains(next);
            case CLOSED -> Set.of(OPEN).contains(next); // Reopen flow
        };
    }
}
