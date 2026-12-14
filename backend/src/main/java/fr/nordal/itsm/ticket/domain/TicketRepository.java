package fr.nordal.itsm.ticket.domain;

import java.util.Optional;

/** Port: where tickets are kept. Implemented by the persistence adapter. */
public interface TicketRepository {

    /** Stores a ticket that was just opened; its reference is unique (RG-11). */
    void add(Ticket ticket);

    /**
     * Stores a ticket opened with an idempotency key, in the same row.
     *
     * @throws DuplicateIdempotencyKeyException if the creator already used this key
     */
    void add(Ticket ticket, IdempotentCreation creation);

    /** A stored ticket, whoever may see it: visibility is the caller's business (RG-12). */
    Optional<Ticket> findByReference(TicketReference reference);

    /** The ticket this person created with this key, if any (a key belongs to its creator). */
    Optional<StoredCreation> findCreation(UserId creator, IdempotencyKey key);
}
