package fr.nordal.itsm.shared;

/**
 * The client sent an idempotency key it already used for another request (ADR-008, rule 14): a
 * client bug. Answered with a 422 Problem Details, code IDEMPOTENCY_KEY_REUSED.
 */
public class IdempotencyKeyReusedException extends RuntimeException {

    public IdempotencyKeyReusedException() {
        super("This Idempotency-Key was already used for a different request");
    }
}
