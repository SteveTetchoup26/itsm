package fr.nordal.itsm.ticket.domain;

import fr.nordal.itsm.shared.InvalidValueException;

/** Detail of the problem or request: required, 5,000 characters at most (§8.2). */
public record Description(String value) {

    static final int MAX_LENGTH = 5_000;

    public Description {
        value = Text.required("description", value);
        if (Text.length(value) > MAX_LENGTH) {
            throw new InvalidValueException(
                    "description", "The description must have at most %d characters".formatted(MAX_LENGTH));
        }
    }
}
