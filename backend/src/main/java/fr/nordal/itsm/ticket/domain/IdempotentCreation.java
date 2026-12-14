package fr.nordal.itsm.ticket.domain;

/**
 * A creation made with an idempotency key, as stored with its ticket.
 *
 * @param fingerprint SHA-256 of the request as received, in hexadecimal: a replay has the same one
 */
public record IdempotentCreation(IdempotencyKey key, String fingerprint) {}
