package fr.nordal.itsm.ticket.domain;

/** Incident (something is broken) or service request (something is wanted). */
public enum TicketType {
    INCIDENT("INC"),
    SERVICE_REQUEST("REQ");

    private final String prefix;

    TicketType(String prefix) {
        this.prefix = prefix;
    }

    /** Prefix of the reference: INC-2026-000123. */
    public String prefix() {
        return prefix;
    }
}
