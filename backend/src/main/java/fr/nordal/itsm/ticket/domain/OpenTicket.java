package fr.nordal.itsm.ticket.domain;

/**
 * What a person answers when opening a ticket. No priority: it is computed (RG-01). Checked by
 * {@link Ticket#open}, not here, so that every rule of the opening stays in one place.
 *
 * @param requester the person concerned; {@code null} means the creator
 */
public record OpenTicket(
        TicketType type,
        Title title,
        Description description,
        UserId requester,
        CategoryId category,
        Impact impact,
        Urgency urgency) {}
