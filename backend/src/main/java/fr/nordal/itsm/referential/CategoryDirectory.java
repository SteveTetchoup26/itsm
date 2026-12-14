package fr.nordal.itsm.referential;

import java.util.OptionalLong;

/** Public API of the referential module for the other modules: where tickets of a category go. */
public interface CategoryDirectory {

    /**
     * The default support group of a category (its own, or the one of its root category), when
     * the category can receive tickets: an active subcategory of an active root. Empty otherwise,
     * root categories included.
     */
    OptionalLong defaultGroupOfActiveCategory(long categoryId);
}
