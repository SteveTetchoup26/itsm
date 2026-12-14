package fr.nordal.itsm.ticket.adapter.out.referential;

import fr.nordal.itsm.referential.CategoryDirectory;
import fr.nordal.itsm.ticket.domain.CategoryId;
import fr.nordal.itsm.ticket.domain.CategoryRouting;
import fr.nordal.itsm.ticket.domain.SupportGroupId;
import java.util.Optional;
import org.springframework.stereotype.Component;

/** Implements the routing port with the public API of the referential module (ADR-006). */
@Component
class ReferentialCategoryRouting implements CategoryRouting {

    private final CategoryDirectory categories;

    ReferentialCategoryRouting(CategoryDirectory categories) {
        this.categories = categories;
    }

    @Override
    public Optional<SupportGroupId> defaultGroupOfActiveCategory(CategoryId category) {
        var group = categories.defaultGroupOfActiveCategory(category.value());
        return group.isPresent() ? Optional.of(new SupportGroupId(group.getAsLong())) : Optional.empty();
    }
}
