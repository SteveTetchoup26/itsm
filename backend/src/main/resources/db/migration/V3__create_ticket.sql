-- Tickets (US-01) and the counters behind their references (RG-11).
-- Functional specification §8.2 to §8.4. A ticket is never deleted (RG-10): no DELETE grant.
-- SLA deadlines arrive with the sla module (I3), the assigned technician with US-02.

-- One row per (type, year): the last number given. Incremented in the transaction that creates
-- the ticket, so the row lock serializes the creations of a type and a rollback gives the number
-- back: no gap, no reuse (RG-11), and numbering restarts at 1 each year with a new row.
CREATE TABLE TICKET_REFERENCE_COUNTER (
    TICKET_TYPE    VARCHAR2(20 CHAR) NOT NULL,
    REFERENCE_YEAR NUMBER(4)         NOT NULL,
    LAST_NUMBER    NUMBER(6)         NOT NULL,
    CONSTRAINT PK_TICKET_REFERENCE_COUNTER PRIMARY KEY (TICKET_TYPE, REFERENCE_YEAR),
    CONSTRAINT CK_TICKET_REFERENCE_COUNTER_TYPE CHECK (TICKET_TYPE IN ('INCIDENT', 'SERVICE_REQUEST')),
    CONSTRAINT CK_TICKET_REFERENCE_COUNTER_NUMBER CHECK (LAST_NUMBER BETWEEN 1 AND 999999)
);

CREATE TABLE TICKET (
    ID                NUMBER GENERATED ALWAYS AS IDENTITY,
    REFERENCE         VARCHAR2(15 CHAR)  NOT NULL,
    TICKET_TYPE       VARCHAR2(20 CHAR)  NOT NULL,
    TITLE             VARCHAR2(120 CHAR) NOT NULL,
    -- 5,000 characters can take up to 20,000 bytes in UTF-8: beyond the 4,000 bytes of a
    -- VARCHAR2 when MAX_STRING_SIZE = STANDARD (Oracle Free); a CLOB works everywhere.
    DESCRIPTION       CLOB               NOT NULL,
    -- Identifiers given by the identity provider: people are not stored in the application.
    REQUESTER_ID      VARCHAR2(64 CHAR)  NOT NULL,
    CREATED_BY        VARCHAR2(64 CHAR)  NOT NULL,
    -- Tables of the referential module: foreign keys are allowed in the database (ADR-006).
    CATEGORY_ID       NUMBER             NOT NULL,
    ASSIGNED_GROUP_ID NUMBER             NOT NULL,
    IMPACT            VARCHAR2(10 CHAR)  NOT NULL,
    URGENCY           VARCHAR2(10 CHAR)  NOT NULL,
    -- RG-01 in the database too: a virtual column, computed from impact and urgency, never
    -- written by anyone, but readable, sortable and indexable like any column.
    PRIORITY          VARCHAR2(2 CHAR) GENERATED ALWAYS AS (
                          CASE
                              WHEN IMPACT = 'HIGH' AND URGENCY = 'HIGH' THEN 'P1'
                              WHEN IMPACT = 'HIGH' AND URGENCY = 'MEDIUM' THEN 'P2'
                              WHEN IMPACT = 'MEDIUM' AND URGENCY = 'HIGH' THEN 'P2'
                              WHEN IMPACT = 'HIGH' AND URGENCY = 'LOW' THEN 'P3'
                              WHEN IMPACT = 'MEDIUM' AND URGENCY = 'MEDIUM' THEN 'P3'
                              WHEN IMPACT = 'LOW' AND URGENCY = 'HIGH' THEN 'P3'
                              ELSE 'P4'
                          END) VIRTUAL,
    STATUS            VARCHAR2(20 CHAR)  DEFAULT 'NEW' NOT NULL,
    CREATED_AT        TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    -- Optimistic locking (RG-15): an update based on an old version changes no row.
    VERSION           NUMBER(10)         DEFAULT 0 NOT NULL,
    CONSTRAINT PK_TICKET PRIMARY KEY (ID),
    CONSTRAINT UK_TICKET_REFERENCE UNIQUE (REFERENCE),
    CONSTRAINT CK_TICKET_TYPE CHECK (TICKET_TYPE IN ('INCIDENT', 'SERVICE_REQUEST')),
    CONSTRAINT CK_TICKET_REFERENCE CHECK (
        REGEXP_LIKE(REFERENCE, '^(INC|REQ)-[0-9]{4}-[0-9]{6}$')
        AND SUBSTR(REFERENCE, 1, 3) = CASE TICKET_TYPE WHEN 'INCIDENT' THEN 'INC' ELSE 'REQ' END),
    CONSTRAINT CK_TICKET_TITLE CHECK (LENGTH(TITLE) >= 5),
    CONSTRAINT CK_TICKET_DESCRIPTION CHECK (LENGTH(DESCRIPTION) <= 5000),
    CONSTRAINT CK_TICKET_IMPACT CHECK (IMPACT IN ('HIGH', 'MEDIUM', 'LOW')),
    CONSTRAINT CK_TICKET_URGENCY CHECK (URGENCY IN ('HIGH', 'MEDIUM', 'LOW')),
    CONSTRAINT CK_TICKET_STATUS CHECK (STATUS IN
        ('NEW', 'ASSIGNED', 'IN_PROGRESS', 'ON_HOLD', 'RESOLVED', 'CLOSED', 'CANCELLED')),
    CONSTRAINT FK_TICKET_CATEGORY FOREIGN KEY (CATEGORY_ID) REFERENCES CATEGORY (ID),
    CONSTRAINT FK_TICKET_ASSIGNED_GROUP FOREIGN KEY (ASSIGNED_GROUP_ID) REFERENCES SUPPORT_GROUP (ID)
);

-- Foreign keys (locks on the referential tables) and the questions asked most often: the queue
-- of a group, the tickets a person opened or is concerned by (RG-12).
CREATE INDEX IX_TICKET_CATEGORY ON TICKET (CATEGORY_ID);
CREATE INDEX IX_TICKET_ASSIGNED_GROUP ON TICKET (ASSIGNED_GROUP_ID, STATUS);
CREATE INDEX IX_TICKET_REQUESTER ON TICKET (REQUESTER_ID);
CREATE INDEX IX_TICKET_CREATED_BY ON TICKET (CREATED_BY);

-- Never DELETE: a ticket is cancelled, not deleted (RG-10); a counter is never reset (RG-11).
GRANT SELECT, INSERT, UPDATE ON TICKET TO ITSM_APP_ROLE;
GRANT SELECT, INSERT, UPDATE ON TICKET_REFERENCE_COUNTER TO ITSM_APP_ROLE;
