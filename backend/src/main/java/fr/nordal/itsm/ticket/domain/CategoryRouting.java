package fr.nordal.itsm.ticket.domain;

import java.util.Optional;

/**
 * Port: where a ticket of a category goes. Implemented with the referential module, which owns the
 * categories (ADR-006): the domain only knows identifiers.
 */
@FunctionalInterface
public interface CategoryRouting {

    /**
     * The default group of the category (its own, or the one of its root category), if the
     * category can receive tickets: it exists and is active, as is its root. Empty otherwise.
     */
    Optional<SupportGroupId> defaultGroupOfActiveCategory(CategoryId category);
}
