package fr.nordal.itsm.ticket.application;

import fr.nordal.itsm.shared.CurrentUser;
import fr.nordal.itsm.shared.InvalidValueException;
import fr.nordal.itsm.shared.OperationNotAllowedException;
import fr.nordal.itsm.shared.Role;
import fr.nordal.itsm.ticket.domain.CategoryRouting;
import fr.nordal.itsm.ticket.domain.OpenTicket;
import fr.nordal.itsm.ticket.domain.SupportGroupId;
import fr.nordal.itsm.ticket.domain.Ticket;
import fr.nordal.itsm.ticket.domain.TicketReferenceGenerator;
import fr.nordal.itsm.ticket.domain.TicketRepository;
import fr.nordal.itsm.ticket.domain.UserId;
import java.time.Clock;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * US-01: a person opens a ticket. Orchestrates, holds no business rule of its own: rights, routing
 * and time come in, the domain decides, the ticket goes out through its port.
 */
@Service
public class OpenTicketService {

    private final CategoryRouting routing;
    private final TicketReferenceGenerator references;
    private final TicketRepository tickets;
    private final Clock clock;

    public OpenTicketService(
            CategoryRouting routing, TicketReferenceGenerator references, TicketRepository tickets, Clock clock) {
        this.routing = routing;
        this.references = references;
        this.tickets = tickets;
        this.clock = clock;
    }

    /**
     * One transaction: the reference counter and the ticket are written together, or not at all
     * (a failure gives the number back, RG-11).
     */
    @Transactional
    public Ticket open(OpenTicket request, CurrentUser user) {
        Objects.requireNonNull(request.category(), "category");
        UserId creator = new UserId(user.id());
        if (request.requester() != null && !request.requester().equals(creator) && !mayActForOthers(user)) {
            throw new OperationNotAllowedException(
                    "Only technicians and managers open a ticket on behalf of someone else");
        }
        SupportGroupId group = routing.defaultGroupOfActiveCategory(request.category())
                .orElseThrow(() -> new InvalidValueException("categoryId", "Choose an active subcategory"));

        Ticket ticket = Ticket.open(request, group, creator, clock.instant(), references);
        tickets.add(ticket);
        return ticket;
    }

    // Rights matrix §11, "Créer un ticket pour un tiers".
    private static boolean mayActForOthers(CurrentUser user) {
        return user.hasRole(Role.TECHNICIAN) || user.hasRole(Role.MANAGER);
    }
}
