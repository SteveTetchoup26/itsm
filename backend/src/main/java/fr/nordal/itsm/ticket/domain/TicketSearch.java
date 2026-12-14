package fr.nordal.itsm.ticket.domain;

/** Port: lists of tickets, read for display (US-02). Separate from {@link TicketRepository}, which writes. */
public interface TicketSearch {

    TicketSummaryPage find(MyTicketsQuery query);
}
