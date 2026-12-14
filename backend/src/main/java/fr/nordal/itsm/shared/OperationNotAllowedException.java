package fr.nordal.itsm.shared;

/**
 * The current user may not perform this operation (rights matrix, functional specification §11).
 * Answered with a 403 Problem Details (ADR-008).
 */
public class OperationNotAllowedException extends RuntimeException {

    public OperationNotAllowedException(String message) {
        super(message);
    }
}
