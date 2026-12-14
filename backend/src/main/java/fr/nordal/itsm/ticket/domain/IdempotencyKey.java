package fr.nordal.itsm.ticket.domain;

import fr.nordal.itsm.shared.InvalidValueException;
import java.util.regex.Pattern;

/**
 * Chosen by the client, one per intention to create (ADR-008, rule 14): a request replayed with
 * the same key returns the first result. Untrusted input: bounded length and alphabet, as in V4.
 */
public record IdempotencyKey(String value) {

    private static final Pattern FORMAT = Pattern.compile("[A-Za-z0-9_.:-]{8,64}");

    public IdempotencyKey {
        if (value == null || !FORMAT.matcher(value).matches()) {
            throw new InvalidValueException(
                    "Idempotency-Key", "Expected 8 to 64 letters, digits or _ . : - (a UUID, for instance)");
        }
    }
}
