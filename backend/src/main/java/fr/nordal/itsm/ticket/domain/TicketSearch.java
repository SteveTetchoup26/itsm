package fr.nordal.itsm.ticket.domain;

import java.util.List;

/** Port: lists of tickets, read for display (US-02). Separate from {@link TicketRepository}, which writes. */
public interface TicketSearch {

    TicketSummaryPage find(MyTicketsQuery query);

    /** The public events of a ticket, oldest first (US-03): what its requester may see (§8.7). */
    List<TicketEvent> publicHistory(TicketReference reference);
}
