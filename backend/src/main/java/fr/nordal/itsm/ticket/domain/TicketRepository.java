package fr.nordal.itsm.ticket.domain;

/** Port: where tickets are kept. Implemented by the persistence adapter. */
public interface TicketRepository {

    /** Stores a ticket that was just opened; its reference is unique (RG-11). */
    void add(Ticket ticket);
}
