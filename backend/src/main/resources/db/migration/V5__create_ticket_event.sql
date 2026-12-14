-- History of a ticket (functional specification §8.7): every change is recorded with its author,
-- its date, and the old and new values. Immutable (RG-09): the application may add events, never
-- change or remove one. The requester only sees the public events (US-03).

CREATE TABLE TICKET_EVENT (
    ID          NUMBER GENERATED ALWAYS AS IDENTITY,
    TICKET_ID   NUMBER            NOT NULL,
    EVENT_TYPE  VARCHAR2(30 CHAR) NOT NULL,
    -- PUBLIC: seen by the requester; INTERNAL: technicians and managers only (§8.7, RG-13).
    VISIBILITY  VARCHAR2(10 CHAR) NOT NULL,
    -- Identifier given by the identity provider, like TICKET.CREATED_BY.
    ACTOR_ID    VARCHAR2(64 CHAR) NOT NULL,
    OCCURRED_AT TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    -- What changed, old and new values: its shape depends on the event (a status, a group, a
    -- comment...), hence a JSON document rather than one column per case. Native JSON type of
    -- Oracle 23ai: the database refuses anything that is not valid JSON, and stores it in a binary
    -- form (OSON) that is read without parsing the text again.
    DETAILS     JSON,
    CONSTRAINT PK_TICKET_EVENT PRIMARY KEY (ID),
    CONSTRAINT FK_TICKET_EVENT_TICKET FOREIGN KEY (TICKET_ID) REFERENCES TICKET (ID),
    -- One value per kind of event; each user story that records a new kind extends this list.
    CONSTRAINT CK_TICKET_EVENT_TYPE CHECK (EVENT_TYPE IN ('CREATED')),
    CONSTRAINT CK_TICKET_EVENT_VISIBILITY CHECK (VISIBILITY IN ('PUBLIC', 'INTERNAL'))
);

-- The history of one ticket, in the order it happened: a single condition, so the rows come out of
-- the index already sorted (unlike the OR of the ticket list, US-02). Also covers the foreign key.
CREATE INDEX IX_TICKET_EVENT_TICKET ON TICKET_EVENT (TICKET_ID, OCCURRED_AT, ID);

-- Tickets created before this migration get their creation event, so that every ticket has one.
-- They were all created NEW; their priority has never changed (no requalification yet).
INSERT INTO TICKET_EVENT (TICKET_ID, EVENT_TYPE, VISIBILITY, ACTOR_ID, OCCURRED_AT, DETAILS)
SELECT ID, 'CREATED', 'PUBLIC', CREATED_BY, CREATED_AT,
       JSON_OBJECT('status' VALUE 'NEW', 'priority' VALUE PRIORITY)
FROM TICKET;

-- Insert only (RG-09): no UPDATE, no DELETE for the application.
GRANT SELECT, INSERT ON TICKET_EVENT TO ITSM_APP_ROLE;
