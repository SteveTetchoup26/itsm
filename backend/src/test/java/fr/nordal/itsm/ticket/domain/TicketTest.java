package fr.nordal.itsm.ticket.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import java.time.Instant;
import java.time.Year;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Opening a ticket (functional specification §8.2): what is set, what is computed. */
class TicketTest {

    private static final UserId SOPHIE = new UserId("00000000-0000-4000-8000-000000000001");
    private static final UserId KARIM = new UserId("00000000-0000-4000-8000-000000000002");
    private static final SupportGroupId WORKSTATION = new SupportGroupId(1);
    private static final Instant NOW = Instant.parse("2026-09-24T07:10:00Z");

    // Stands in for the database: numbers each (type, year) from 1, and records what it was asked.
    private final List<String> requestedSequences = new ArrayList<>();
    private final TicketReferenceGenerator references = (type, year) -> {
        requestedSequences.add(type.prefix() + "-" + year);
        return new TicketReference(type, year, 123);
    };

    @Test
    void a_new_ticket_is_new_with_a_reference_and_a_computed_priority() {
        Ticket ticket = Ticket.open(incident(SOPHIE), WORKSTATION, SOPHIE, NOW, references);

        assertThat(ticket.reference()).hasToString("INC-2026-000123");
        assertThat(ticket.status()).isEqualTo(TicketStatus.NEW);
        assertThat(ticket.priority()).isEqualTo(Priority.P2);
        assertThat(ticket.type()).isEqualTo(TicketType.INCIDENT);
        assertThat(ticket.title().value()).isEqualTo("Écran noir au démarrage");
        assertThat(ticket.category()).isEqualTo(new CategoryId(7));
        assertThat(ticket.assignedGroup()).isEqualTo(WORKSTATION);
        assertThat(ticket.createdAt()).isEqualTo(NOW);
    }

    @Test
    void the_requester_is_the_creator_unless_someone_else_is_named() {
        assertThat(Ticket.open(incident(null), WORKSTATION, SOPHIE, NOW, references)
                        .requester())
                .isEqualTo(SOPHIE);

        // A technician opens a ticket on behalf of a colleague (§5.1).
        Ticket onBehalf = Ticket.open(incident(SOPHIE), WORKSTATION, KARIM, NOW, references);
        assertThat(onBehalf.requester()).isEqualTo(SOPHIE);
        assertThat(onBehalf.createdBy()).isEqualTo(KARIM);
    }

    @Test
    void the_year_of_the_reference_is_the_year_in_paris() {
        // 23:30 UTC on 31 December is already 00:30 on 1 January in Paris.
        Instant newYearsEveInUtc = Instant.parse("2026-12-31T23:30:00Z");

        Ticket ticket = Ticket.open(incident(SOPHIE), WORKSTATION, SOPHIE, newYearsEveInUtc, references);

        assertThat(requestedSequences).containsExactly("INC-2027");
        assertThat(ticket.reference().year()).isEqualTo(Year.of(2027));
    }

    @Test
    void refuses_a_reference_of_another_sequence() {
        TicketReferenceGenerator wrongType = (type, year) -> new TicketReference(TicketType.SERVICE_REQUEST, year, 1);
        TicketReferenceGenerator wrongYear = (type, year) -> new TicketReference(type, Year.of(2025), 1);

        assertThatIllegalStateException()
                .isThrownBy(() -> Ticket.open(incident(SOPHIE), WORKSTATION, SOPHIE, NOW, wrongType));
        assertThatIllegalStateException()
                .isThrownBy(() -> Ticket.open(incident(SOPHIE), WORKSTATION, SOPHIE, NOW, wrongYear));
    }

    @Test
    void every_answer_except_the_requester_is_required() {
        var missingImpact = new OpenTicket(
                TicketType.INCIDENT,
                new Title("Écran noir au démarrage"),
                new Description("L'écran reste noir."),
                null,
                new CategoryId(7),
                null,
                Urgency.MEDIUM);

        assertThatNullPointerException()
                .isThrownBy(() -> Ticket.open(missingImpact, WORKSTATION, SOPHIE, NOW, references));
        assertThatNullPointerException()
                .isThrownBy(() -> Ticket.open(incident(null), WORKSTATION, null, NOW, references));
        assertThatNullPointerException().isThrownBy(() -> Ticket.open(incident(null), null, SOPHIE, NOW, references));
    }

    @Test
    void is_identified_by_its_reference_not_by_its_content() {
        Ticket first = Ticket.open(incident(SOPHIE), WORKSTATION, SOPHIE, NOW, references);
        Ticket sameReference = Ticket.open(incident(KARIM), WORKSTATION, KARIM, NOW.plusSeconds(60), references);
        Ticket otherReference = Ticket.open(
                incident(SOPHIE), WORKSTATION, SOPHIE, NOW, (type, year) -> new TicketReference(type, year, 124));

        assertThat(first).isEqualTo(sameReference).hasSameHashCodeAs(sameReference);
        assertThat(first).isNotEqualTo(otherReference);
    }

    @Test
    void opening_records_a_public_creation_event() {
        Ticket ticket = Ticket.open(incident(SOPHIE), WORKSTATION, KARIM, NOW, references);

        assertThat(ticket.newEvents())
                .containsExactly(new TicketEvent(
                        TicketEventType.CREATED,
                        EventVisibility.PUBLIC,
                        KARIM,
                        NOW,
                        java.util.Map.of("status", "NEW", "priority", "P2")));
    }

    @Test
    void a_restored_ticket_has_no_new_event() {
        Ticket opened = Ticket.open(incident(SOPHIE), WORKSTATION, SOPHIE, NOW, references);

        Ticket restored =
                Ticket.restore(opened.reference(), incident(SOPHIE), WORKSTATION, SOPHIE, TicketStatus.NEW, NOW);

        assertThat(restored.newEvents()).isEmpty();
    }

    @Test
    void the_requester_and_the_creator_see_the_ticket_nobody_else() {
        // Karim opened it for Sophie.
        Ticket ticket = Ticket.open(incident(SOPHIE), WORKSTATION, KARIM, NOW, references);
        UserId julie = new UserId("00000000-0000-4000-8000-000000000003");

        assertThat(ticket.isVisibleTo(SOPHIE)).isTrue();
        assertThat(ticket.isVisibleTo(KARIM)).isTrue();
        assertThat(ticket.isVisibleTo(julie)).isFalse();
    }

    private static OpenTicket incident(UserId requester) {
        return new OpenTicket(
                TicketType.INCIDENT,
                new Title("Écran noir au démarrage"),
                new Description("L'écran reste noir après le logo du fabricant."),
                requester,
                new CategoryId(7),
                Impact.HIGH,
                Urgency.MEDIUM);
    }
}
