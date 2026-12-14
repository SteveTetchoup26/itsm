package fr.nordal.itsm.ticket.domain;

/** A ticket found by its idempotency key, with the fingerprint of the request that created it. */
public record StoredCreation(Ticket ticket, String fingerprint) {}
