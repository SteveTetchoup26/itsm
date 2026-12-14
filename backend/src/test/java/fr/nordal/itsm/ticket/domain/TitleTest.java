package fr.nordal.itsm.ticket.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.nordal.itsm.shared.InvalidValueException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Title: 5 to 120 characters (functional specification §8.2). */
class TitleTest {

    @Test
    void keeps_a_valid_title_without_surrounding_spaces() {
        assertThat(new Title("  Écran noir  ").value()).isEqualTo("Écran noir");
    }

    @Test
    void accepts_the_limits() {
        assertThat(new Title("a".repeat(5)).value()).hasSize(5);
        assertThat(new Title("é".repeat(120)).value()).hasSize(120);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "     ", "abcd", "  abcd  "})
    void refuses_a_missing_or_too_short_title(String value) {
        assertThatThrownBy(() -> new Title(value))
                .isInstanceOf(InvalidValueException.class)
                .extracting("field")
                .isEqualTo("title");
    }

    @Test
    void refuses_a_title_longer_than_120_characters() {
        assertThatThrownBy(() -> new Title("a".repeat(121))).isInstanceOf(InvalidValueException.class);
    }

    @Test
    void counts_characters_not_java_chars() {
        // An emoji is one character for the user and for Oracle (VARCHAR2 ... CHAR), two Java chars.
        String fiveEmojis = "🔥".repeat(5);
        assertThat(fiveEmojis).hasSize(10);
        assertThat(new Title(fiveEmojis).value()).isEqualTo(fiveEmojis);
        assertThatThrownBy(() -> new Title("🔥".repeat(121))).isInstanceOf(InvalidValueException.class);
    }
}
