package fr.nordal.itsm.ticket.domain;

import fr.nordal.itsm.shared.InvalidValueException;
import java.util.Objects;
import java.util.Set;

/**
 * The tickets a person requested or created (RG-12), a page at a time (ADR-008, rule 4).
 *
 * @param statuses the statuses to keep; empty for all
 * @param newestFirst order of creation: newest first, or oldest first
 * @param page from 0
 * @param size 1 to {@value #MAX_SIZE}: a client cannot ask for the whole table at once
 */
public record MyTicketsQuery(UserId person, Set<TicketStatus> statuses, boolean newestFirst, int page, int size) {

    public static final int MAX_SIZE = 100;

    public MyTicketsQuery {
        Objects.requireNonNull(person, "person");
        statuses = statuses == null ? Set.of() : Set.copyOf(statuses);
        if (page < 0) {
            throw new InvalidValueException("page", "The page starts at 0");
        }
        if (size < 1 || size > MAX_SIZE) {
            throw new InvalidValueException("size", "The size must be between 1 and " + MAX_SIZE);
        }
    }

    /** Rows to skip. A long: page × size can go beyond an int. */
    public long offset() {
        return (long) page * size;
    }
}
