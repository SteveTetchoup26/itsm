package fr.nordal.itsm.ticket.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.nordal.itsm.OracleIntegrationTest;
import fr.nordal.itsm.ticket.domain.CategoryId;
import fr.nordal.itsm.ticket.domain.Description;
import fr.nordal.itsm.ticket.domain.Impact;
import fr.nordal.itsm.ticket.domain.OpenTicket;
import fr.nordal.itsm.ticket.domain.SupportGroupId;
import fr.nordal.itsm.ticket.domain.Ticket;
import fr.nordal.itsm.ticket.domain.TicketReferenceGenerator;
import fr.nordal.itsm.ticket.domain.TicketRepository;
import fr.nordal.itsm.ticket.domain.TicketType;
import fr.nordal.itsm.ticket.domain.Title;
import fr.nordal.itsm.ticket.domain.Urgency;
import fr.nordal.itsm.ticket.domain.UserId;
import java.time.Instant;
import java.time.Year;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * The persistence adapter against Oracle: references (RG-11) and storage of a ticket. Test data
 * uses years before 2000, which no real ticket can have, and is removed by the schema owner.
 */
class TicketPersistenceIT extends OracleIntegrationTest {

    private static final UserId SOPHIE = new UserId("00000000-0000-4000-8000-000000000001");

    @Autowired
    TicketReferenceGenerator references;

    @Autowired
    TicketRepository tickets;

    @Autowired
    TransactionTemplate transaction;

    @Autowired
    JdbcClient applicationJdbcClient;

    @AfterEach
    void removeTestData() {
        JdbcClient owner = ownerJdbcClient();
        // The history first: its foreign key forbids removing a ticket that still has events.
        owner.sql("DELETE FROM TICKET_EVENT WHERE TICKET_ID IN (SELECT ID FROM TICKET WHERE REFERENCE LIKE '%-19__-%')")
                .update();
        owner.sql("DELETE FROM TICKET WHERE REFERENCE LIKE '%-19__-%'").update();
        owner.sql("DELETE FROM TICKET_REFERENCE_COUNTER WHERE REFERENCE_YEAR < 2000")
                .update();
    }

    @Test
    void numbers_follow_each_other_per_type_and_restart_each_year() {
        assertThat(nextInItsOwnTransaction(TicketType.INCIDENT, 1998)).isEqualTo("INC-1998-000001");
        assertThat(nextInItsOwnTransaction(TicketType.INCIDENT, 1998)).isEqualTo("INC-1998-000002");
        assertThat(nextInItsOwnTransaction(TicketType.SERVICE_REQUEST, 1998)).isEqualTo("REQ-1998-000001");
        assertThat(nextInItsOwnTransaction(TicketType.INCIDENT, 1997)).isEqualTo("INC-1997-000001");
    }

    @Test
    void a_rolled_back_creation_gives_its_number_back() {
        transaction.executeWithoutResult(status -> {
            assertThat(references.next(TicketType.INCIDENT, Year.of(1996))).hasToString("INC-1996-000001");
            status.setRollbackOnly();
        });

        assertThat(nextInItsOwnTransaction(TicketType.INCIDENT, 1996)).isEqualTo("INC-1996-000001");
    }

    @Test
    void refuses_to_give_a_number_outside_a_transaction() {
        Year year = Year.of(1995);

        assertThatThrownBy(() -> references.next(TicketType.INCIDENT, year))
                .isInstanceOf(IllegalTransactionStateException.class);
    }

    @Test
    void simultaneous_creations_never_get_the_same_number() throws Exception {
        // Ten creations at once, including the first of the year: each gets its own number.
        List<Callable<String>> creations = IntStream.range(0, 10)
                .mapToObj(i -> (Callable<String>) () -> nextInItsOwnTransaction(TicketType.INCIDENT, 1994))
                .toList();

        List<String> numbers;
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            numbers = executor.invokeAll(creations).stream()
                    .map(TicketPersistenceIT::result)
                    .toList();
        }

        assertThat(numbers)
                .containsExactlyInAnyOrderElementsOf(IntStream.rangeClosed(1, 10)
                        .mapToObj("INC-1994-%06d"::formatted)
                        .toList());
    }

    @Test
    void stores_a_ticket_and_oracle_agrees_with_the_domain_on_every_priority() {
        for (Impact impact : Impact.values()) {
            for (Urgency urgency : Urgency.values()) {
                Ticket ticket = transaction.execute(status -> {
                    Ticket opened = Ticket.open(
                            request(impact, urgency),
                            workstationGroup(),
                            SOPHIE,
                            Instant.parse("1999-06-01T10:00:00Z"),
                            references);
                    tickets.add(opened);
                    return opened;
                });

                assertThat(applicationJdbcClient
                                .sql("SELECT PRIORITY FROM TICKET WHERE REFERENCE = :reference")
                                .param("reference", ticket.reference().toString())
                                .query(String.class)
                                .single())
                        .as("impact %s, urgency %s", impact, urgency)
                        .isEqualTo(ticket.priority().name());
            }
        }
    }

    private String nextInItsOwnTransaction(TicketType type, int year) {
        return transaction
                .execute(status -> references.next(type, Year.of(year)))
                .toString();
    }

    private OpenTicket request(Impact impact, Urgency urgency) {
        long category = applicationJdbcClient
                .sql("SELECT ID FROM CATEGORY WHERE CODE = 'HW_WORKSTATION'")
                .query(Long.class)
                .single();
        return new OpenTicket(
                TicketType.INCIDENT,
                new Title("Écran noir au démarrage"),
                new Description("L'écran reste noir après le logo du fabricant."),
                null,
                new CategoryId(category),
                impact,
                urgency);
    }

    private SupportGroupId workstationGroup() {
        return new SupportGroupId(applicationJdbcClient
                .sql("SELECT ID FROM SUPPORT_GROUP WHERE CODE = 'WORKSTATION'")
                .query(Long.class)
                .single());
    }

    private static String result(Future<String> future) {
        try {
            return future.get();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
