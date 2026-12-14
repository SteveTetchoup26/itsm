package fr.nordal.itsm.ticket.domain;

/** How many people are affected (functional specification §8.3). */
public enum Impact {
    /** A site or the whole company. */
    HIGH,
    /** A team. */
    MEDIUM,
    /** One person. */
    LOW
}
