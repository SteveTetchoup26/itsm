package fr.nordal.itsm.ticket.domain;

/** Life cycle of a ticket (functional specification §8.4); transitions arrive with US-02. */
public enum TicketStatus {
    NEW,
    ASSIGNED,
    IN_PROGRESS,
    ON_HOLD,
    RESOLVED,
    CLOSED,
    CANCELLED
}
