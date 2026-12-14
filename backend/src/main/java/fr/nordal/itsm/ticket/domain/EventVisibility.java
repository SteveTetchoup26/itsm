package fr.nordal.itsm.ticket.domain;

/** Who may see an event of the history (§8.7, RG-13). */
public enum EventVisibility {
    /** The requester too. */
    PUBLIC,
    /** Technicians and managers only. */
    INTERNAL
}
