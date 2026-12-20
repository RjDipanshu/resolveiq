package com.resolveiq.ticketservice.event;

public record EmailNotificationEvent(
        String to,
        String subject,
        String headline,
        String bodyText,
        Long ticketId
) {}
