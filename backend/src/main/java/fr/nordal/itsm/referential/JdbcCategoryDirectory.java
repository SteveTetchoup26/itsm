package fr.nordal.itsm.referential;

import java.util.OptionalLong;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
class JdbcCategoryDirectory implements CategoryDirectory {

    // Same rules as the category tree offered to users (CategoryRepository): active category,
    // active root, group of the category or of its root.
    private static final String DEFAULT_GROUP = """
            SELECT COALESCE(c.DEFAULT_GROUP_ID, p.DEFAULT_GROUP_ID)
            FROM CATEGORY c
            LEFT JOIN CATEGORY p ON p.ID = c.PARENT_ID
            WHERE c.ID = :id
              AND c.ACTIVE
              AND (p.ID IS NULL OR p.ACTIVE)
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
