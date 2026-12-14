package fr.nordal.itsm.ticket.domain;

import fr.nordal.itsm.shared.InvalidValueException;

/** A support group of the referential module, by identifier only (ADR-006). */
public record SupportGroupId(long value) {

    public SupportGroupId {
        if (value < 1) {
            throw new InvalidValueException("assignedGroup", "Unknown support group");
        }
    }
}
