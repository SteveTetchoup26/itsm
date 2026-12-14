package fr.nordal.itsm.ticket.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.nordal.itsm.shared.InvalidValueException;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Paging rules of ADR-008 (rule 4). */
class MyTicketsQueryTest {

    private static final UserId SOPHIE = new UserId("00000000-0000-4000-8000-000000000001");

    @Test
    void a_page_starts_at_0_and_holds_1_to_100_tickets() {
        Set<TicketStatus> all = Set.of();
        assertThat(new MyTicketsQuery(SOPHIE, Set.of(), true, 0, 1).offset()).isZero();
        assertThat(new MyTicketsQuery(SOPHIE, Set.of(), true, 2, 100).offset()).isEqualTo(200);

        assertThatThrownBy(() -> new MyTicketsQuery(SOPHIE, all, true, -1, 10))
                .isInstanceOf(InvalidValueException.class)
                .extracting("field")
                .isEqualTo("page");
        assertThatThrownBy(() -> new MyTicketsQuery(SOPHIE, all, true, 0, 101))
                .isInstanceOf(InvalidValueException.class)
                .extracting("field")
                .isEqualTo("size");
        assertThatThrownBy(() -> new MyTicketsQuery(SOPHIE, all, true, 0, 0)).isInstanceOf(InvalidValueException.class);
    }

    @Test
    void the_offset_does_not_overflow_an_int() {
        assertThat(new MyTicketsQuery(SOPHIE, Set.of(), true, Integer.MAX_VALUE, 100).offset())
                .isEqualTo(Integer.MAX_VALUE * 100L);
    }

    @Test
    void no_status_means_every_status() {
        assertThat(new MyTicketsQuery(SOPHIE, null, true, 0, 10).statuses()).isEmpty();
    }
}
