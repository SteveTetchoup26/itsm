package fr.nordal.itsm.ticket.adapter.out.persistence;

import fr.nordal.itsm.ticket.domain.DuplicateIdempotencyKeyException;
import fr.nordal.itsm.ticket.domain.IdempotencyKey;
import fr.nordal.itsm.ticket.domain.IdempotentCreation;
import fr.nordal.itsm.ticket.domain.StoredCreation;
import fr.nordal.itsm.ticket.domain.Ticket;
import fr.nordal.itsm.ticket.domain.TicketRepository;
import fr.nordal.itsm.ticket.domain.UserId;
import java.util.Optional;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Repository;

/** Implements the port of the domain with JPA. */
@Repository
class JpaTicketRepository implements TicketRepository {

    private static final String IDEMPOTENCY_INDEX = "UK_TICKET_IDEMPOTENCY";

    private final TicketJpaRepository tickets;

    JpaTicketRepository(TicketJpaRepository tickets) {
        this.tickets = tickets;
    }

    @Override
    public void add(Ticket ticket) {
        tickets.save(TicketEntity.of(ticket));
    }

    // Flushed at once: a simultaneous creation with the same key fails here, on the unique index of
    // V4, and not later at commit, where the caller could no longer tell what happened.
    @Override
    public void add(Ticket ticket, IdempotentCreation creation) {
        try {
            tickets.saveAndFlush(TicketEntity.of(ticket, creation));
        } catch (DataIntegrityViolationException e) {
            if (String.valueOf(e.getMessage()).contains(IDEMPOTENCY_INDEX)) {
                throw new DuplicateIdempotencyKeyException(e);
            }
            throw e;
        }
    }

    @Override
    public Optional<StoredCreation> findCreation(UserId creator, IdempotencyKey key) {
        return tickets.findByCreatedByAndIdempotencyKey(creator.value(), key.value())
                .map(entity -> new StoredCreation(entity.toDomain(), entity.requestFingerprint()));
    }
}
