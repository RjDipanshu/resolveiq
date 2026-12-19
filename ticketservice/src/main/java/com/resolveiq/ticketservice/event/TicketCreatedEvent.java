package com.resolveiq.ticketservice.event;

public record TicketCreatedEvent(Long ticketId, String title, String description) {}
