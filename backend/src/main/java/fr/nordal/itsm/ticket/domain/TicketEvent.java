package fr.nordal.itsm.ticket.domain;

import java.time.Instant;
import java.util.Map;
import java.util.Objects;

/**
 * One entry of the history of a ticket (§8.7): who, when, what. Never changed once recorded (RG-09).
 *
 * @param details the new values, and the old ones when something changed (shape depends on the type)
 */
public record TicketEvent(
        TicketEventType type,
        EventVisibility visibility,
        UserId actor,
        Instant occurredAt,
        Map<String, String> details) {

    public TicketEvent {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(visibility, "visibility");
        Objects.requireNonNull(actor, "actor");
        Objects.requireNonNull(occurredAt, "occurredAt");
        details = details == null ? Map.of() : Map.copyOf(details);
    }
}
