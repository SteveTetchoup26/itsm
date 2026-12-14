package fr.nordal.itsm.ticket.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.nordal.itsm.shared.CurrentUser;
import fr.nordal.itsm.shared.InvalidValueException;
import fr.nordal.itsm.shared.OperationNotAllowedException;
import fr.nordal.itsm.shared.Role;
import fr.nordal.itsm.ticket.domain.CategoryId;
import fr.nordal.itsm.ticket.domain.CategoryRouting;
import fr.nordal.itsm.ticket.domain.Description;
import fr.nordal.itsm.ticket.domain.Impact;
import fr.nordal.itsm.ticket.domain.OpenTicket;
import fr.nordal.itsm.ticket.domain.SupportGroupId;
import fr.nordal.itsm.ticket.domain.Ticket;
import fr.nordal.itsm.ticket.domain.TicketReference;
import fr.nordal.itsm.ticket.domain.TicketRepository;
import fr.nordal.itsm.ticket.domain.TicketType;
import fr.nordal.itsm.ticket.domain.Title;
import fr.nordal.itsm.ticket.domain.Urgency;
import fr.nordal.itsm.ticket.domain.UserId;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** US-01, the use case alone: hand-written fakes stand in for the database and the referential. */
class OpenTicketServiceTest {

    private static final CurrentUser SOPHIE = user("00000000-0000-4000-8000-000000000001", Role.USER);
    private static final CurrentUser KARIM = user("00000000-0000-4000-8000-000000000002", Role.USER, Role.TECHNICIAN);
    private static final CurrentUser MARC = user("00000000-0000-4000-8000-000000000004", Role.USER, Role.ADMIN);

    private static final CategoryId WORKSTATION_CATEGORY = new CategoryId(7);
    private static final CategoryId INACTIVE_CATEGORY = new CategoryId(8);
    private static final SupportGroupId WORKSTATION_GROUP = new SupportGroupId(1);
    private static final Instant NOW = Instant.parse("2026-09-24T07:10:00Z");

    private final List<Ticket> stored = new ArrayList<>();
    private final TicketRepository tickets = stored::add;
    private final CategoryRouting routing = category ->
            Optional.ofNullable(Map.of(WORKSTATION_CATEGORY, WORKSTATION_GROUP).get(category));

    private final OpenTicketService service = new OpenTicketService(
            routing, (type, year) -> new TicketReference(type, year, 123), tickets, Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void opens_and_stores_the_ticket_in_the_group_of_its_category() {
        // US-01: "Poste de travail", one person, blocking -> P3, group "Poste de travail".
        Ticket ticket = service.open(request(WORKSTATION_CATEGORY, null), SOPHIE);

        assertThat(stored).containsExactly(ticket);
        assertThat(ticket.assignedGroup()).isEqualTo(WORKSTATION_GROUP);
        assertThat(ticket.priority().name()).isEqualTo("P3");
        assertThat(ticket.reference()).hasToString("INC-2026-000123");
        assertThat(ticket.createdBy()).isEqualTo(new UserId(SOPHIE.id()));
        assertThat(ticket.requester()).isEqualTo(new UserId(SOPHIE.id()));
        assertThat(ticket.createdAt()).isEqualTo(NOW);
    }

    @Test
    void refuses_an_unknown_or_inactive_category() {
        assertThatThrownBy(() -> service.open(request(INACTIVE_CATEGORY, null), SOPHIE))
                .isInstanceOf(InvalidValueException.class)
                .extracting("field")
                .isEqualTo("categoryId");
        assertThat(stored).isEmpty();
    }

    @Test
    void a_user_may_name_themselves_as_requester() {
        Ticket ticket = service.open(request(WORKSTATION_CATEGORY, new UserId(SOPHIE.id())), SOPHIE);

        assertThat(ticket.requester()).isEqualTo(new UserId(SOPHIE.id()));
    }

    @Test
    void only_technicians_and_managers_open_a_ticket_for_someone_else() {
        // Rights matrix §11: "Créer un ticket pour un tiers": USER no, TECHNICIAN and MANAGER yes, ADMIN no.
        UserId julie = new UserId("00000000-0000-4000-8000-000000000003");

        assertThatThrownBy(() -> service.open(request(WORKSTATION_CATEGORY, julie), SOPHIE))
                .isInstanceOf(OperationNotAllowedException.class);
        assertThatThrownBy(() -> service.open(request(WORKSTATION_CATEGORY, julie), MARC))
                .isInstanceOf(OperationNotAllowedException.class);
        assertThat(stored).isEmpty();

        Ticket onBehalf = service.open(request(WORKSTATION_CATEGORY, julie), KARIM);
        assertThat(onBehalf.requester()).isEqualTo(julie);
        assertThat(onBehalf.createdBy()).isEqualTo(new UserId(KARIM.id()));
    }

    private static OpenTicket request(CategoryId category, UserId requester) {
        return new OpenTicket(
                TicketType.INCIDENT,
                new Title("Écran noir au démarrage"),
                new Description("L'écran reste noir après le logo du fabricant."),
                requester,
                category,
                Impact.LOW,
                Urgency.HIGH);
    }

    private static CurrentUser user(String id, Role... roles) {
        return new CurrentUser(id, "username", null, null, Set.of(roles));
    }
}
