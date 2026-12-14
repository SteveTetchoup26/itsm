package fr.nordal.itsm.ticket.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.nordal.itsm.shared.CurrentUser;
import fr.nordal.itsm.shared.ResourceNotFoundException;
import fr.nordal.itsm.shared.Role;
import fr.nordal.itsm.ticket.domain.CategoryId;
import fr.nordal.itsm.ticket.domain.Description;
import fr.nordal.itsm.ticket.domain.IdempotencyKey;
import fr.nordal.itsm.ticket.domain.IdempotentCreation;
import fr.nordal.itsm.ticket.domain.Impact;
import fr.nordal.itsm.ticket.domain.MyTicketsQuery;
import fr.nordal.itsm.ticket.domain.OpenTicket;
import fr.nordal.itsm.ticket.domain.StoredCreation;
import fr.nordal.itsm.ticket.domain.SupportGroupId;
import fr.nordal.itsm.ticket.domain.Ticket;
import fr.nordal.itsm.ticket.domain.TicketEvent;
import fr.nordal.itsm.ticket.domain.TicketReference;
import fr.nordal.itsm.ticket.domain.TicketRepository;
import fr.nordal.itsm.ticket.domain.TicketSearch;
import fr.nordal.itsm.ticket.domain.TicketSummaryPage;
import fr.nordal.itsm.ticket.domain.TicketType;
import fr.nordal.itsm.ticket.domain.Title;
import fr.nordal.itsm.ticket.domain.Urgency;
import fr.nordal.itsm.ticket.domain.UserId;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** US-03, the use case alone: who may read a ticket, and what the others get. */
class ViewTicketServiceTest {

    private static final CurrentUser SOPHIE = user("00000000-0000-4000-8000-000000000001");
    private static final CurrentUser KARIM = user("00000000-0000-4000-8000-000000000002");
    private static final CurrentUser JULIE = user("00000000-0000-4000-8000-000000000003");
    private static final Instant NOW = Instant.parse("2026-09-24T07:10:00Z");

    // Karim opened it for Sophie.
    private final Ticket ticket = Ticket.open(
            new OpenTicket(
                    TicketType.INCIDENT,
                    new Title("Écran noir au démarrage"),
                    new Description("L'écran reste noir."),
                    new UserId(SOPHIE.id()),
                    new CategoryId(7),
                    Impact.LOW,
                    Urgency.HIGH),
            new SupportGroupId(1),
            new UserId(KARIM.id()),
            NOW,
            (type, year) -> new TicketReference(type, year, 123));

    private final ViewTicketService service = new ViewTicketService(new OneTicket(), new HistoryOfOneTicket());

    @Test
    void the_requester_and_the_creator_read_the_ticket_and_its_public_history() {
        TicketView forSophie = service.view("INC-2026-000123", SOPHIE);
        TicketView forKarim = service.view("INC-2026-000123", KARIM);

        assertThat(forSophie.ticket()).isEqualTo(ticket);
        assertThat(forSophie.history()).isEqualTo(ticket.newEvents());
        assertThat(forKarim.ticket()).isEqualTo(ticket);
    }

    @Test
    void someone_else_gets_the_same_answer_as_for_a_ticket_that_does_not_exist() {
        assertThatThrownBy(() -> service.view("INC-2026-000123", JULIE))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("No ticket INC-2026-000123.");
        assertThatThrownBy(() -> service.view("INC-2026-999999", SOPHIE))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("No ticket INC-2026-999999.");
        assertThatThrownBy(() -> service.view("not-a-reference", SOPHIE)).isInstanceOf(ResourceNotFoundException.class);
    }

    private static CurrentUser user(String id) {
        return new CurrentUser(id, "username", null, null, Set.of(Role.USER));
    }

    private final class OneTicket implements TicketRepository {

        @Override
        public Optional<Ticket> findByReference(TicketReference reference) {
            return Optional.of(ticket).filter(t -> t.reference().equals(reference));
        }

        @Override
        public void add(Ticket ticket) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void add(Ticket ticket, IdempotentCreation creation) {
            throw new UnsupportedOperationException();
        }

        @Override
        public Optional<StoredCreation> findCreation(UserId creator, IdempotencyKey key) {
            throw new UnsupportedOperationException();
        }
    }

    private final class HistoryOfOneTicket implements TicketSearch {

        @Override
        public List<TicketEvent> publicHistory(TicketReference reference) {
            return reference.equals(ticket.reference()) ? ticket.newEvents() : List.of();
        }

        @Override
        public TicketSummaryPage find(MyTicketsQuery query) {
            throw new UnsupportedOperationException();
        }
    }
}
