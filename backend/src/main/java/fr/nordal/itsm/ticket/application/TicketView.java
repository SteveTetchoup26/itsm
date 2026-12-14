package fr.nordal.itsm.ticket.application;

import fr.nordal.itsm.ticket.domain.Ticket;
import fr.nordal.itsm.ticket.domain.TicketEvent;
import java.util.List;

/** A ticket and the part of its history the reader may see. */
public record TicketView(Ticket ticket, List<TicketEvent> history) {

    public TicketView {
        history = List.copyOf(history);
    }
}
