-- Idempotency-Key on ticket creation (ADR-008, rule 14): a replayed request returns the ticket
-- created the first time instead of a duplicate. Kept on the ticket itself, written in the same
-- transaction: the key exists if and only if its ticket does.

-- Nullable: the header is optional, and adding nullable columns only changes the dictionary
-- (no rewrite of existing rows).
ALTER TABLE TICKET ADD (
    -- Chosen by the client, one per intention to create (typically a UUID).
    IDEMPOTENCY_KEY     VARCHAR2(64 CHAR),
    -- SHA-256 of the request, in hexadecimal: the same key with another content is a client bug.
    REQUEST_FINGERPRINT VARCHAR2(64 CHAR),
    CONSTRAINT CK_TICKET_IDEMPOTENCY_KEY CHECK (REGEXP_LIKE(IDEMPOTENCY_KEY, '^[A-Za-z0-9_.:-]{8,64}$')),
    CONSTRAINT CK_TICKET_REQUEST_FINGERPRINT CHECK (REGEXP_LIKE(REQUEST_FINGERPRINT, '^[0-9a-f]{64}$')),
    -- Both or neither: a key without its fingerprint could not tell a replay from a misuse.
    CONSTRAINT CK_TICKET_IDEMPOTENCY_PAIR CHECK (
        (IDEMPOTENCY_KEY IS NULL AND REQUEST_FINGERPRINT IS NULL)
        OR (IDEMPOTENCY_KEY IS NOT NULL AND REQUEST_FINGERPRINT IS NOT NULL))
);

-- One key per person: a key is never shared between users (nobody gets someone else's ticket by
-- sending their key). Not a plain UNIQUE (CREATED_BY, IDEMPOTENCY_KEY): Oracle would see two
-- tickets of the same person without key as duplicates, because a composite key is compared as
-- soon as one of its columns is not null. The expressions are both NULL without a key, and Oracle
-- does not index a row whose indexed values are all NULL: only tickets with a key are constrained.
-- A second creation with the same key waits for the first one to commit, then fails on this index.
CREATE UNIQUE INDEX UK_TICKET_IDEMPOTENCY ON TICKET (
    CASE WHEN IDEMPOTENCY_KEY IS NOT NULL THEN CREATED_BY END,
    IDEMPOTENCY_KEY
);

-- No new grant: SELECT, INSERT and UPDATE on TICKET already cover the new columns (V3).
