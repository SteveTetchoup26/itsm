package fr.nordal.itsm.ticket.domain;

/**
 * Raised by {@link TicketRepository#add(Ticket, IdempotentCreation)} when another creation with the
 * same key and creator was stored first (two simultaneous requests). The current transaction is
 * lost; the caller retries in a new one, which finds the first ticket.
 */
public class DuplicateIdempotencyKeyException extends RuntimeException {

    public DuplicateIdempotencyKeyException(Throwable cause) {
        super("A ticket was already created with this idempotency key", cause);
    }
}
