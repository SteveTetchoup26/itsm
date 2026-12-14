package fr.nordal.itsm.ticket.domain;

import fr.nordal.itsm.shared.InvalidValueException;

/** Short summary of the ticket: 5 to 120 characters, surrounding spaces removed (§8.2). */
public record Title(String value) {

    static final int MIN_LENGTH = 5;
    static final int MAX_LENGTH = 120;

    public Title {
        value = Text.required("title", value);
        int length = Text.length(value);
        if (length < MIN_LENGTH || length > MAX_LENGTH) {
            throw new InvalidValueException(
                    "title", "The title must have %d to %d characters".formatted(MIN_LENGTH, MAX_LENGTH));
        }
    }
}
