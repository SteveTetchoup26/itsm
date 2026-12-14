package fr.nordal.itsm.ticket.domain;

import java.time.Instant;

/** What a list shows of a ticket: read as is, no aggregate is loaded (US-02). */
public record TicketSummary(
        TicketReference reference,
        TicketType type,
        String title,
        TicketStatus status,
        Priority priority,
        Instant createdAt) {}
