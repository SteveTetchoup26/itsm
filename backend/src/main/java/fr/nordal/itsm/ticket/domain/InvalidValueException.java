package fr.nordal.itsm.ticket.domain;

/**
 * A value breaks a rule of the domain. Carries the name of the field, so that the API can answer
 * with the same detail as for a request validation error (ADR-008).
 */
public class InvalidValueException extends RuntimeException {

    private final String field;

    public InvalidValueException(String field, String message) {
        super(message);
        this.field = field;
    }

    public String field() {
        return field;
    }
}
