package fr.nordal.itsm.ticket.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import fr.nordal.itsm.OracleIntegrationTest;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * US-02, technical criterion 2: the list of "my tickets" uses the requester and creator indexes of
 * V3, combined by a BITMAP OR, and never reads the whole table. On an almost empty
 * table the optimizer rightly prefers a full scan, so the test first loads a realistic volume (5,000
 * tickets, 500 requesters, 250 creators) and gathers statistics, then explains the exact statement
 * of {@link JdbcTicketSearch}.
 */
class TicketListPlanIT extends OracleIntegrationTest {

    @Autowired
    DataSource applicationDataSource;

    @AfterEach
    void removeLoad() {
        ownerJdbcClient()
                .sql("DELETE FROM TICKET WHERE REFERENCE LIKE '%-1990-%'")
                .update();
    }

    @Test
    void my_tickets_are_read_through_the_requester_and_creator_indexes() throws SQLException {
        ownerJdbcClient().sql("""
                        INSERT INTO TICKET (REFERENCE, TICKET_TYPE, TITLE, DESCRIPTION, REQUESTER_ID, CREATED_BY,
                                            CATEGORY_ID, ASSIGNED_GROUP_ID, IMPACT, URGENCY, CREATED_AT)
                        SELECT 'INC-1990-' || LPAD(LEVEL, 6, '0'), 'INCIDENT', 'Plan test', 'Plan test',
                               'plan-requester-' || MOD(LEVEL, 500), 'plan-creator-' || MOD(LEVEL, 250),
                               (SELECT ID FROM CATEGORY WHERE CODE = 'HW_WORKSTATION'),
                               (SELECT ID FROM SUPPORT_GROUP WHERE CODE = 'WORKSTATION'),
                               'LOW', 'LOW', SYSTIMESTAMP - NUMTODSINTERVAL(LEVEL, 'MINUTE')
                        FROM DUAL CONNECT BY LEVEL <= 5000
                        """).update();
        ownerJdbcClient()
                .sql("BEGIN DBMS_STATS.GATHER_TABLE_STATS(USER, 'TICKET', cascade => TRUE); END;")
                .update();

        String plan = plan(JdbcTicketSearch.pageSql(JdbcTicketSearch.MINE, true));
        System.out.println(plan);

        assertThat(plan).contains("IX_TICKET_REQUESTER", "IX_TICKET_CREATED_BY").doesNotContain("TABLE ACCESS FULL");
    }

    // EXPLAIN PLAN and its display must run on the same connection: PLAN_TABLE is a temporary table,
    // private to the session. A plain Statement keeps the bind names of the query (:person...):
    // the optimizer plans without knowing their values, as for any bound execution.
    private String plan(String sql) throws SQLException {
        try (Connection connection = applicationDataSource.getConnection();
                Statement statement = connection.createStatement()) {
            statement.execute("EXPLAIN PLAN FOR " + sql);
            List<String> lines = new ArrayList<>();
            try (var rows = statement.executeQuery("SELECT PLAN_TABLE_OUTPUT FROM TABLE(DBMS_XPLAN.DISPLAY())")) {
                while (rows.next()) {
                    lines.add(rows.getString(1));
                }
            }
            return String.join("\n", lines);
        }
    }
}
