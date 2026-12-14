package fr.nordal.itsm.ticket.adapter.out.persistence;

import fr.nordal.itsm.ticket.domain.Ticket;
import fr.nordal.itsm.ticket.domain.TicketRepository;
import org.springframework.stereotype.Repository;

/** Implements the port of the domain with JPA. */
@Repository
class JpaTicketRepository implements TicketRepository {

    private final TicketJpaRepository tickets;

    JpaTicketRepository(TicketJpaRepository tickets) {
        this.tickets = tickets;
    }

    @Override
    public void add(Ticket ticket) {
        tickets.save(TicketEntity.of(ticket));
    }
}
