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
import java.util.EnumSet;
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

    // Every statement is a literal, written in full: nothing is assembled at run time, so no value
    // can ever end up in the SQL text (injection). Requester or creator (RG-12); the status filter is
    // always there, with every status when the client asks for none. ID completes the order: two
    // tickets created at the same instant always come in the same order, so a ticket never jumps
    // from one page to the next. Bind names avoid Oracle reserved words (OFFSET, SIZE), which give
    // ORA-01745 when the text is sent as is (EXPLAIN PLAN in TicketListPlanIT).

    static final String PAGE_NEWEST_FIRST = """
            SELECT t.REFERENCE, t.TICKET_TYPE, t.TITLE, t.STATUS, t.PRIORITY, t.CREATED_AT
            FROM TICKET t
            WHERE (t.REQUESTER_ID = :person OR t.CREATED_BY = :person) AND t.STATUS IN (:statuses)
            ORDER BY t.CREATED_AT DESC, t.ID DESC
            OFFSET :rowsToSkip ROWS FETCH NEXT :pageSize ROWS ONLY
            """;

    static final String PAGE_OLDEST_FIRST = """
            SELECT t.REFERENCE, t.TICKET_TYPE, t.TITLE, t.STATUS, t.PRIORITY, t.CREATED_AT
            FROM TICKET t
            WHERE (t.REQUESTER_ID = :person OR t.CREATED_BY = :person) AND t.STATUS IN (:statuses)
            ORDER BY t.CREATED_AT ASC, t.ID ASC
            OFFSET :rowsToSkip ROWS FETCH NEXT :pageSize ROWS ONLY
            """;

    static final String COUNT = """
            SELECT COUNT(*)
            FROM TICKET t
            WHERE (t.REQUESTER_ID = :person OR t.CREATED_BY = :person) AND t.STATUS IN (:statuses)
            """;

    private final JdbcClient jdbcClient;

    JdbcTicketSearch(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    public TicketSummaryPage find(MyTicketsQuery query) {
        List<String> statuses = (query.statuses().isEmpty() ? EnumSet.allOf(TicketStatus.class) : query.statuses())
                .stream().map(Enum::name).sorted().toList();
        List<TicketSummary> content = jdbcClient
                .sql(query.newestFirst() ? PAGE_NEWEST_FIRST : PAGE_OLDEST_FIRST)
                .param("person", query.person().value())
                .param("statuses", statuses)
                .param("rowsToSkip", query.offset())
                .param("pageSize", query.size())
                .query(JdbcTicketSearch::summary)
                .list();
        long total = jdbcClient
                .sql(COUNT)
                .param("person", query.person().value())
                .param("statuses", statuses)
                .query(Long.class)
                .single();
        return new TicketSummaryPage(content, query.page(), query.size(), total);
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
