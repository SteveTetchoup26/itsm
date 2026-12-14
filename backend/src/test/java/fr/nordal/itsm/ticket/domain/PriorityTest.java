package fr.nordal.itsm.ticket.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** RG-01: the priority comes from the matrix of the functional specification §8.3, nothing else. */
class PriorityTest {

    @ParameterizedTest(name = "impact {0}, urgency {1} -> {2}")
    @CsvSource({
        "HIGH,   HIGH,   P1",
        "HIGH,   MEDIUM, P2",
        "HIGH,   LOW,    P3",
        "MEDIUM, HIGH,   P2",
        "MEDIUM, MEDIUM, P3",
        "MEDIUM, LOW,    P4",
        "LOW,    HIGH,   P3",
        "LOW,    MEDIUM, P4",
        "LOW,    LOW,    P4"
    })
    void follows_the_matrix_of_the_specification(Impact impact, Urgency urgency, Priority expected) {
        assertThat(Priority.of(impact, urgency)).isEqualTo(expected);
    }

    @Test
    void needs_both_answers() {
        assertThatNullPointerException().isThrownBy(() -> Priority.of(null, Urgency.HIGH));
        assertThatNullPointerException().isThrownBy(() -> Priority.of(Impact.HIGH, null));
    }
}
