package fr.nordal.itsm.ticket.application;

import fr.nordal.itsm.ticket.domain.Ticket;

/**
 * Result of an opening.
 *
 * @param replayed true when the request repeated an earlier one (same idempotency key and content):
 *     nothing was created, this is the ticket of the first request
 */
public record OpenedTicket(Ticket ticket, boolean replayed) {}
