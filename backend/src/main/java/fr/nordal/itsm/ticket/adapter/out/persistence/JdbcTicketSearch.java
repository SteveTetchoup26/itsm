package fr.nordal.itsm.ticket.adapter.out.persistence;

import fr.nordal.itsm.ticket.domain.MyTicketsQuery;
import fr.nordal.itsm.ticket.domain.Priority;
import fr.nordal.itsm.ticket.domain.TicketReference;
import fr.nordal.itsm.ticket.domain.TicketSearch;
import fr.nordal.itsm.ticket.domain.TicketStatus;
import fr.nordal.itsm.ticket.domain.TicketSummary;
import fr.nordal.itsm.ticket.domain.TicketSummaryPage;
import fr.nordal.itsm.ticket.domain.TicketType;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * Lists read with plain SQL rather than JPA: a list loads no aggregate, and the exact statement
 * must be known to check its execution plan (TicketListPlanIT): the OR is served by the two
 * single-column indexes of V3 combined (BITMAP OR), then the rows found are sorted. A date column
 * in those indexes would not avoid that sort (the BITMAP OR loses their order), so none was added.
 */
@Component
class JdbcTicketSearch implements TicketSearch {

    // Requester or creator (RG-12). ID completes the order: two tickets created at the same instant
    // always come in the same order, so a ticket never jumps from one page to the next.
    static final String MINE = "(t.REQUESTER_ID = :person OR t.CREATED_BY = :person)";
    static final String WITH_STATUS = " AND t.STATUS IN (:statuses)";

    private final JdbcClient jdbcClient;

    JdbcTicketSearch(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    public TicketSummaryPage find(MyTicketsQuery query) {
        String where = MINE + (query.statuses().isEmpty() ? "" : WITH_STATUS);
        List<TicketSummary> content = bind(jdbcClient.sql(pageSql(where, query.newestFirst())), query)
                .param("rowsToSkip", query.offset())
                .param("pageSize", query.size())
                .query(JdbcTicketSearch::summary)
                .list();
        long total = bind(jdbcClient.sql("SELECT COUNT(*) FROM TICKET t WHERE " + where), query)
                .query(Long.class)
                .single();
        return new TicketSummaryPage(content, query.page(), query.size(), total);
    }

    // Bind names avoid Oracle reserved words (OFFSET, SIZE): ORA-01745 when the text is sent as is.
    /** The statement of a page, also used by the plan test. The direction comes from a boolean, never from the client. */
    static String pageSql(String where, boolean newestFirst) {
        String direction = newestFirst ? "DESC" : "ASC";
        return """
                SELECT t.REFERENCE, t.TICKET_TYPE, t.TITLE, t.STATUS, t.PRIORITY, t.CREATED_AT
                FROM TICKET t
                WHERE %s
                ORDER BY t.CREATED_AT %s, t.ID %s
                OFFSET :rowsToSkip ROWS FETCH NEXT :pageSize ROWS ONLY
                """.formatted(where, direction, direction);
    }

    private static JdbcClient.StatementSpec bind(JdbcClient.StatementSpec statement, MyTicketsQuery query) {
        statement = statement.param("person", query.person().value());
        if (!query.statuses().isEmpty()) {
            statement = statement.param(
                    "statuses",
                    query.statuses().stream().map(Enum::name).sorted().toList());
        }
        return statement;
    }

    private static TicketSummary summary(ResultSet row, int rowNumber) throws SQLException {
        return new TicketSummary(
                TicketReference.parse(row.getString("REFERENCE")),
                TicketType.valueOf(row.getString("TICKET_TYPE")),
                row.getString("TITLE"),
                TicketStatus.valueOf(row.getString("STATUS")),
                Priority.valueOf(row.getString("PRIORITY")),
                // TIMESTAMP WITH TIME ZONE: read with its offset, independent of the JVM time zone.
                row.getObject("CREATED_AT", OffsetDateTime.class).toInstant());
    }
}
