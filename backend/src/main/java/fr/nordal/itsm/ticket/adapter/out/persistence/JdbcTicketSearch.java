package fr.nordal.itsm.ticket.adapter.out.persistence;

import fr.nordal.itsm.ticket.domain.EventVisibility;
import fr.nordal.itsm.ticket.domain.MyTicketsQuery;
import fr.nordal.itsm.ticket.domain.Priority;
import fr.nordal.itsm.ticket.domain.TicketEvent;
import fr.nordal.itsm.ticket.domain.TicketEventType;
import fr.nordal.itsm.ticket.domain.TicketReference;
import fr.nordal.itsm.ticket.domain.TicketSearch;
import fr.nordal.itsm.ticket.domain.TicketStatus;
import fr.nordal.itsm.ticket.domain.TicketSummary;
import fr.nordal.itsm.ticket.domain.TicketSummaryPage;
import fr.nordal.itsm.ticket.domain.TicketType;
import fr.nordal.itsm.ticket.domain.UserId;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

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

    // Public events only (§8.7): the internal ones are never read for a requester. Single condition
    // on the ticket: IX_TICKET_EVENT_TICKET returns the rows already in date order.
    static final String PUBLIC_HISTORY = """
            SELECT e.EVENT_TYPE, e.VISIBILITY, e.ACTOR_ID, e.OCCURRED_AT,
                   JSON_SERIALIZE(e.DETAILS RETURNING VARCHAR2(4000)) AS DETAILS
            FROM TICKET_EVENT e
            JOIN TICKET t ON t.ID = e.TICKET_ID
            WHERE t.REFERENCE = :reference AND e.VISIBILITY = 'PUBLIC'
            ORDER BY e.OCCURRED_AT, e.ID
            """;

    private static final TypeReference<Map<String, String>> DETAILS = new TypeReference<>() {};

    private final JdbcClient jdbcClient;
    private final JsonMapper json;

    JdbcTicketSearch(JdbcClient jdbcClient, JsonMapper json) {
        this.jdbcClient = jdbcClient;
        this.json = json;
    }

    @Override
    public List<TicketEvent> publicHistory(TicketReference reference) {
        return jdbcClient
                .sql(PUBLIC_HISTORY)
                .param("reference", reference.toString())
                .query((row, rowNumber) -> {
                    String details = row.getString("DETAILS");
                    return new TicketEvent(
                            TicketEventType.valueOf(row.getString("EVENT_TYPE")),
                            EventVisibility.valueOf(row.getString("VISIBILITY")),
                            new UserId(row.getString("ACTOR_ID")),
                            row.getObject("OCCURRED_AT", OffsetDateTime.class).toInstant(),
                            details == null ? Map.of() : json.readValue(details, DETAILS));
                })
                .list();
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
