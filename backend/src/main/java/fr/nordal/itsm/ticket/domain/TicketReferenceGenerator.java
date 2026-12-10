package fr.nordal.itsm.ticket.domain;

import java.time.Year;

/**
 * Port: gives the next reference of a type for a year. The numbers are unique and never reused
 * (RG-11); how they are kept (Oracle sequence, counter table) belongs to the adapter (US-01).
 */
@FunctionalInterface
public interface TicketReferenceGenerator {

    TicketReference next(TicketType type, Year year);
}
