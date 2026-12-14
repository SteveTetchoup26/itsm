package fr.nordal.itsm.ticket.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.nordal.itsm.shared.InvalidValueException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Description: required, 5,000 characters at most (functional specification §8.2). */
class DescriptionTest {

    @Test
    void keeps_line_breaks_inside_the_text() {
        assertThat(new Description("\nLigne 1\n\nLigne 2\n").value()).isEqualTo("Ligne 1\n\nLigne 2");
    }

    @Test
    void accepts_5000_characters() {
        assertThat(new Description("é".repeat(5000)).value()).hasSize(5000);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", " \n\t "})
    void refuses_a_missing_description(String value) {
        assertThatThrownBy(() -> new Description(value))
                .isInstanceOf(InvalidValueException.class)
                .extracting("field")
                .isEqualTo("description");
    }

    @Test
    void refuses_more_than_5000_characters() {
        assertThatThrownBy(() -> new Description("a".repeat(5001))).isInstanceOf(InvalidValueException.class);
    }
}
