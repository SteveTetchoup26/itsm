package fr.nordal.itsm.ticket.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.nordal.itsm.shared.InvalidValueException;
import java.time.Year;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** INC-2026-000123 or REQ-2026-000045 (functional specification §8.2, RG-11). */
class TicketReferenceTest {

    @Test
    void is_written_with_the_prefix_of_the_type_the_year_and_six_digits() {
        assertThat(new TicketReference(TicketType.INCIDENT, Year.of(2026), 123)).hasToString("INC-2026-000123");
        assertThat(new TicketReference(TicketType.SERVICE_REQUEST, Year.of(2026), 45))
                .hasToString("REQ-2026-000045");
    }

    @Test
    void is_read_back_from_its_text() {
        assertThat(TicketReference.parse("REQ-2027-000001"))
                .isEqualTo(new TicketReference(TicketType.SERVICE_REQUEST, Year.of(2027), 1));
    }

    @Test
    void numbers_start_at_1_and_fit_in_six_digits() {
        assertThatThrownBy(() -> new TicketReference(TicketType.INCIDENT, Year.of(2026), 0))
                .isInstanceOf(InvalidValueException.class);
        assertThat(new TicketReference(TicketType.INCIDENT, Year.of(2026), 999_999))
                .hasToString("INC-2026-999999");
        assertThatThrownBy(() -> new TicketReference(TicketType.INCIDENT, Year.of(2026), 1_000_000))
                .isInstanceOf(InvalidValueException.class);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {"", "INC-2026-123", "ABC-2026-000123", "inc-2026-000123", "INC-26-000123", "INC-2026-000000"})
    void refuses_a_malformed_text(String text) {
        assertThatThrownBy(() -> TicketReference.parse(text))
                .isInstanceOf(InvalidValueException.class)
                .extracting("field")
                .isEqualTo("reference");
    }
}
