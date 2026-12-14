package fr.nordal.itsm.referential;

import java.util.OptionalLong;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
class JdbcCategoryDirectory implements CategoryDirectory {

    // A ticket goes in a subcategory (decision of 2026-12-14: "Matériel" alone is too vague to
    // route). Same rules as the tree offered to users: active subcategory, active root, group of
    // the subcategory or of its root.
    private static final String DEFAULT_GROUP = """
            SELECT COALESCE(c.DEFAULT_GROUP_ID, p.DEFAULT_GROUP_ID)
            FROM CATEGORY c
            JOIN CATEGORY p ON p.ID = c.PARENT_ID
            WHERE c.ID = :id
              AND c.ACTIVE
              AND p.ACTIVE
            """;

    private final JdbcClient jdbcClient;

    JdbcCategoryDirectory(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    public OptionalLong defaultGroupOfActiveCategory(long categoryId) {
        return jdbcClient
                .sql(DEFAULT_GROUP)
                .param("id", categoryId)
                .query(Long.class)
                .optional()
                .map(OptionalLong::of)
                .orElseGet(OptionalLong::empty);
    }
}
