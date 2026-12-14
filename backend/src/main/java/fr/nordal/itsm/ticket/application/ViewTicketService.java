package fr.nordal.itsm.ticket.application;

import fr.nordal.itsm.shared.CurrentUser;
import fr.nordal.itsm.shared.InvalidValueException;
import fr.nordal.itsm.shared.ResourceNotFoundException;
import fr.nordal.itsm.ticket.domain.TicketReference;
import fr.nordal.itsm.ticket.domain.TicketRepository;
import fr.nordal.itsm.ticket.domain.TicketSearch;
import fr.nordal.itsm.ticket.domain.UserId;
import org.springframework.stereotype.Service;

/**
 * US-03: the detail and the public history of a ticket. A ticket the reader may not see answers
 * exactly like a ticket that does not exist (RG-12): its existence is never revealed.
 */
@Service
public class ViewTicketService {

    private final TicketRepository tickets;
    private final TicketSearch search;

    public ViewTicketService(TicketRepository tickets, TicketSearch search) {
        this.tickets = tickets;
        this.search = search;
    }

    /** @throws ResourceNotFoundException if the reference is malformed, unknown, or not visible */
    public TicketView view(String reference, CurrentUser user) {
        TicketReference parsed = parse(reference);
        UserId reader = new UserId(user.id());
        return tickets.findByReference(parsed)
                .filter(ticket -> ticket.isVisibleTo(reader))
                .map(ticket -> new TicketView(ticket, search.publicHistory(parsed)))
                .orElseThrow(() -> notFound(reference));
    }

    // A malformed reference cannot exist either: same answer, nothing to learn from the difference.
    private static TicketReference parse(String reference) {
        try {
            return TicketReference.parse(reference);
        } catch (InvalidValueException _) {
            throw notFound(reference);
        }
    }

    private static ResourceNotFoundException notFound(String reference) {
        return new ResourceNotFoundException("No ticket " + reference + ".");
    }
}
