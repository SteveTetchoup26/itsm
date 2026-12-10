package fr.nordal.itsm.referential;

import fr.nordal.itsm.referential.CategoryResponse.SupportGroupSummary;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Reads the category tree. Read only: the reference data changes through migrations until I3. */
@Repository
class CategoryRepository {

    // One query for the whole tree (a few dozen rows). A subcategory is offered only if its root is
    // active too; without its own group it takes the one of its root. French collation: "Écran"
    // sorts with the E.
    private static final String ACTIVE_CATEGORIES = """
            SELECT c.ID, c.CODE, c.LABEL, c.PARENT_ID,
                   g.ID AS GROUP_ID, g.CODE AS GROUP_CODE, g.LABEL AS GROUP_LABEL
            FROM CATEGORY c
            LEFT JOIN CATEGORY p ON p.ID = c.PARENT_ID
            JOIN SUPPORT_GROUP g ON g.ID = COALESCE(c.DEFAULT_GROUP_ID, p.DEFAULT_GROUP_ID)
            WHERE c.ACTIVE
              AND (p.ID IS NULL OR p.ACTIVE)
            ORDER BY NLSSORT(c.LABEL, 'NLS_SORT=FRENCH'), c.ID
            """;

    private final JdbcClient jdbcClient;

    CategoryRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    List<CategoryResponse> activeTree() {
        return tree(jdbcClient.sql(ACTIVE_CATEGORIES).query(CategoryRow.class).list());
    }

    // Rows arrive sorted: roots and subcategories keep that order.
    private static List<CategoryResponse> tree(List<CategoryRow> rows) {
        Map<Long, List<CategoryResponse>> subcategories = new LinkedHashMap<>();
        rows.stream()
                .filter(row -> row.parentId() != null)
                .forEach(row -> subcategories
                        .computeIfAbsent(row.parentId(), parent -> new ArrayList<>())
                        .add(row.toResponse(List.of())));
        return rows.stream()
                .filter(row -> row.parentId() == null)
                .map(row -> row.toResponse(List.copyOf(subcategories.getOrDefault(row.id(), List.of()))))
                .toList();
    }

    record CategoryRow(
            long id, String code, String label, Long parentId, long groupId, String groupCode, String groupLabel) {

        CategoryResponse toResponse(List<CategoryResponse> subcategories) {
            return new CategoryResponse(
                    id, code, label, new SupportGroupSummary(groupId, groupCode, groupLabel), subcategories);
        }
    }
}
