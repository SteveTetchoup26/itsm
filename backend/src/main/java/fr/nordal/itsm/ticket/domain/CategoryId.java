package fr.nordal.itsm.ticket.domain;

import fr.nordal.itsm.shared.InvalidValueException;

/**
 * A category of the referential module, by identifier only: modules do not share objects
 * (ADR-006). Whether it exists and is active is checked when the ticket is opened (US-01).
 */
public record CategoryId(long value) {

    public CategoryId {
        if (value < 1) {
            throw new InvalidValueException("category", "Unknown category");
        }
    }
}
