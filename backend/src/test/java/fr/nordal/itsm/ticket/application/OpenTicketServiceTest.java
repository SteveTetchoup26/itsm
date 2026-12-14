package fr.nordal.itsm.ticket.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.nordal.itsm.shared.CurrentUser;
import fr.nordal.itsm.shared.IdempotencyKeyReusedException;
import fr.nordal.itsm.shared.InvalidValueException;
import fr.nordal.itsm.shared.OperationNotAllowedException;
import fr.nordal.itsm.shared.Role;
import fr.nordal.itsm.ticket.domain.CategoryId;
import fr.nordal.itsm.ticket.domain.CategoryRouting;
import fr.nordal.itsm.ticket.domain.Description;
import fr.nordal.itsm.ticket.domain.DuplicateIdempotencyKeyException;
import fr.nordal.itsm.ticket.domain.IdempotencyKey;
import fr.nordal.itsm.ticket.domain.IdempotentCreation;
import fr.nordal.itsm.ticket.domain.Impact;
import fr.nordal.itsm.ticket.domain.OpenTicket;
import fr.nordal.itsm.ticket.domain.StoredCreation;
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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionOperations;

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
    private final FakeTicketRepository tickets = new FakeTicketRepository();
    private final CategoryRouting routing = category ->
            Optional.ofNullable(Map.of(WORKSTATION_CATEGORY, WORKSTATION_GROUP).get(category));

    // Each creation gets the next number, like the counter table: the first one is 123.
    private final AtomicLong numbers = new AtomicLong(122);

    private final OpenTicketService service = new OpenTicketService(
            routing,
            (type, year) -> new TicketReference(type, year, numbers.incrementAndGet()),
            tickets,
            Clock.fixed(NOW, ZoneOffset.UTC),
            TransactionOperations.withoutTransaction());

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
        OpenTicket inactive = request(INACTIVE_CATEGORY, null);

        assertThatThrownBy(() -> service.open(inactive, SOPHIE))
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

        OpenTicket forJulie = request(WORKSTATION_CATEGORY, julie);

        assertThatThrownBy(() -> service.open(forJulie, SOPHIE)).isInstanceOf(OperationNotAllowedException.class);
        assertThatThrownBy(() -> service.open(forJulie, MARC)).isInstanceOf(OperationNotAllowedException.class);
        assertThat(stored).isEmpty();

        Ticket onBehalf = service.open(forJulie, KARIM);
        assertThat(onBehalf.requester()).isEqualTo(julie);
        assertThat(onBehalf.createdBy()).isEqualTo(new UserId(KARIM.id()));
    }

    @Test
    void a_replayed_creation_returns_the_first_ticket_without_creating_another() {
        IdempotencyKey key = new IdempotencyKey("6f1c2a5e-retry-0001");
        OpenTicket request = request(WORKSTATION_CATEGORY, null);

        OpenedTicket first = service.open(request, SOPHIE, key);
        OpenedTicket replay = service.open(request, SOPHIE, key);

        assertThat(first.replayed()).isFalse();
        assertThat(replay.replayed()).isTrue();
        assertThat(replay.ticket().reference()).isEqualTo(first.ticket().reference());
        assertThat(stored).hasSize(1);
    }

    @Test
    void naming_oneself_as_requester_is_the_same_request_as_naming_no_one() {
        IdempotencyKey key = new IdempotencyKey("6f1c2a5e-retry-0002");
        service.open(request(WORKSTATION_CATEGORY, null), SOPHIE, key);

        OpenedTicket replay = service.open(request(WORKSTATION_CATEGORY, new UserId(SOPHIE.id())), SOPHIE, key);

        assertThat(replay.replayed()).isTrue();
    }

    @Test
    void the_same_key_for_another_request_is_refused() {
        IdempotencyKey key = new IdempotencyKey("6f1c2a5e-retry-0003");
        service.open(request(WORKSTATION_CATEGORY, null), SOPHIE, key);
        OpenTicket another = new OpenTicket(
                TicketType.INCIDENT,
                new Title("Autre chose"),
                new Description("Une autre demande avec la même clé."),
                null,
                WORKSTATION_CATEGORY,
                Impact.LOW,
                Urgency.HIGH);

        assertThatThrownBy(() -> service.open(another, SOPHIE, key)).isInstanceOf(IdempotencyKeyReusedException.class);
        assertThat(stored).hasSize(1);
    }

    @Test
    void a_key_belongs_to_its_creator() {
        IdempotencyKey key = new IdempotencyKey("6f1c2a5e-retry-0004");
        OpenTicket request = request(WORKSTATION_CATEGORY, null);

        OpenedTicket sophies = service.open(request, SOPHIE, key);
        OpenedTicket karims = service.open(request, KARIM, key);

        assertThat(karims.replayed()).isFalse();
        assertThat(karims.ticket().reference()).isNotEqualTo(sophies.ticket().reference());
    }

    @Test
    void when_a_simultaneous_request_with_the_same_key_wins_its_ticket_is_returned() {
        IdempotencyKey key = new IdempotencyKey("6f1c2a5e-retry-0005");
        OpenTicket request = request(WORKSTATION_CATEGORY, null);
        // Another request with the same key commits between our search and our insert.
        tickets.beforeNextAdd(() -> service.open(request, SOPHIE, key));

        OpenedTicket ours = service.open(request, SOPHIE, key);

        assertThat(ours.replayed()).isTrue();
        assertThat(stored).hasSize(1);
        assertThat(ours.ticket().reference()).isEqualTo(stored.getFirst().reference());
    }

    /** In memory, with the unique key (creator, idempotency key) of V4. */
    private final class FakeTicketRepository implements TicketRepository {

        private final Map<String, StoredCreation> creations = new HashMap<>();
        private Runnable beforeNextAdd = () -> {};

        void beforeNextAdd(Runnable action) {
            beforeNextAdd = action;
        }

        @Override
        public void add(Ticket ticket) {
            stored.add(ticket);
        }

        @Override
        public void add(Ticket ticket, IdempotentCreation creation) {
            Runnable action = beforeNextAdd;
            beforeNextAdd = () -> {};
            action.run();
            String id = ticket.createdBy().value() + "/" + creation.key().value();
            if (creations.containsKey(id)) {
                throw new DuplicateIdempotencyKeyException(null);
            }
            creations.put(id, new StoredCreation(ticket, creation.fingerprint()));
            stored.add(ticket);
        }

        @Override
        public Optional<Ticket> findByReference(TicketReference reference) {
            return stored.stream().filter(t -> t.reference().equals(reference)).findFirst();
        }

        @Override
        public Optional<StoredCreation> findCreation(UserId creator, IdempotencyKey key) {
            return Optional.ofNullable(creations.get(creator.value() + "/" + key.value()));
        }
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
