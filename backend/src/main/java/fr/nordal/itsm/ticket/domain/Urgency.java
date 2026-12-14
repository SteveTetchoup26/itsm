package fr.nordal.itsm.ticket.domain;

/** Can the requester still work (functional specification §8.3)? */
public enum Urgency {
    /** Blocking. */
    HIGH,
    /** Hindering. */
    MEDIUM,
    /** Comfort. */
    LOW
}
