package fr.nordal.itsm.ticket.adapter.out.persistence;

import fr.nordal.itsm.ticket.domain.DuplicateIdempotencyKeyException;
import fr.nordal.itsm.ticket.domain.IdempotencyKey;
import fr.nordal.itsm.ticket.domain.IdempotentCreation;
import fr.nordal.itsm.ticket.domain.StoredCreation;
import fr.nordal.itsm.ticket.domain.Ticket;
import fr.nordal.itsm.ticket.domain.TicketEvent;
import fr.nordal.itsm.ticket.domain.TicketReference;
import fr.nordal.itsm.ticket.domain.TicketRepository;
import fr.nordal.itsm.ticket.domain.UserId;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.json.JsonMapper;

/** Implements the port of the domain with JPA. */
@Repository
class JpaTicketRepository implements TicketRepository {

    private static final String IDEMPOTENCY_INDEX = "UK_TICKET_IDEMPOTENCY";

    private static final String INSERT_EVENT = """
            INSERT INTO TICKET_EVENT (TICKET_ID, EVENT_TYPE, VISIBILITY, ACTOR_ID, OCCURRED_AT, DETAILS)
            VALUES (:ticketId, :type, :visibility, :actor, :occurredAt, :details)
            """;

    private final TicketJpaRepository tickets;
    private final JdbcClient jdbcClient;
    private final JsonMapper json;

    JpaTicketRepository(TicketJpaRepository tickets, JdbcClient jdbcClient, JsonMapper json) {
        this.tickets = tickets;
        this.jdbcClient = jdbcClient;
        this.json = json;
    }

    @Override
    public void add(Ticket ticket) {
        addEvents(tickets.saveAndFlush(TicketEntity.of(ticket)), ticket);
    }

    // Flushed at once: a simultaneous creation with the same key fails here, on the unique index of
    // V4, and not later at commit, where the caller could no longer tell what happened.
    @Override
    public void add(Ticket ticket, IdempotentCreation creation) {
        try {
            addEvents(tickets.saveAndFlush(TicketEntity.of(ticket, creation)), ticket);
        } catch (DataIntegrityViolationException e) {
            if (String.valueOf(e.getMessage()).contains(IDEMPOTENCY_INDEX)) {
                throw new DuplicateIdempotencyKeyException(e);
            }
            throw e;
        }
    }

    @Override
    public Optional<Ticket> findByReference(TicketReference reference) {
        return tickets.findByReference(reference.toString()).map(TicketEntity::toDomain);
    }

    // The history is written with plain SQL in the transaction of the ticket (JPA shares its
    // connection): insert only, as the grants allow (RG-09). The ticket was flushed first, so its
    // generated ID exists for the foreign key.
    private void addEvents(TicketEntity stored, Ticket ticket) {
        for (TicketEvent event : ticket.newEvents()) {
            jdbcClient
                    .sql(INSERT_EVENT)
                    .param("ticketId", stored.id())
                    .param("type", event.type().name())
                    .param("visibility", event.visibility().name())
                    .param("actor", event.actor().value())
                    .param("occurredAt", OffsetDateTime.ofInstant(event.occurredAt(), ZoneOffset.UTC))
                    .param("details", json.writeValueAsString(event.details()))
                    .update();
        }
    }

    @Override
    public Optional<StoredCreation> findCreation(UserId creator, IdempotencyKey key) {
        return tickets.findByCreatedByAndIdempotencyKey(creator.value(), key.value())
                .map(entity -> new StoredCreation(entity.toDomain(), entity.requestFingerprint()));
    }
}
