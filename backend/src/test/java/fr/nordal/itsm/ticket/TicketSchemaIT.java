package fr.nordal.itsm.ticket;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.nordal.itsm.OracleIntegrationTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Rules the TICKET table enforces by itself (V3), checked with the application account. Test rows
 * use the year 1999, which no real ticket can have, and are removed by the schema owner.
 */
class TicketSchemaIT extends OracleIntegrationTest {

    @Autowired
    JdbcClient applicationJdbcClient;

    @AfterEach
    void removeTestTickets() {
        // The history first: its foreign key forbids removing a ticket that still has events.
        ownerJdbcClient()
                .sql(
                        "DELETE FROM TICKET_EVENT WHERE TICKET_ID IN (SELECT ID FROM TICKET WHERE REFERENCE LIKE '%-1999-%')")
                .update();
        ownerJdbcClient()
                .sql("DELETE FROM TICKET WHERE REFERENCE LIKE '%-1999-%'")
                .update();
    }

    @ParameterizedTest(name = "impact {0}, urgency {1} -> {2}")
    @CsvSource({
        "HIGH,   HIGH,   P1",
        "HIGH,   MEDIUM, P2",
        "HIGH,   LOW,    P3",
        "MEDIUM, HIGH,   P2",
        "MEDIUM, MEDIUM, P3",
        "MEDIUM, LOW,    P4",
        "LOW,    HIGH,   P3",
        "LOW,    MEDIUM, P4",
        "LOW,    LOW,    P4"
    })
    void the_database_computes_the_same_priority_as_the_domain(String impact, String urgency, String priority) {
        insert("INC-1999-000001", "INCIDENT", impact, urgency, "Description");

        assertThat(applicationJdbcClient
                        .sql("SELECT PRIORITY FROM TICKET WHERE REFERENCE = 'INC-1999-000001'")
                        .query(String.class)
                        .single())
                .isEqualTo(priority);
    }

    @Test
    void a_new_ticket_is_new_at_version_0() {
        insert("REQ-1999-000001", "SERVICE_REQUEST", "LOW", "LOW", "Description");

        assertThat(applicationJdbcClient
                        .sql("SELECT STATUS || ' ' || VERSION FROM TICKET WHERE REFERENCE = 'REQ-1999-000001'")
                        .query(String.class)
                        .single())
                .isEqualTo("NEW 0");
    }

    @Test
    void the_reference_must_match_the_type() {
        assertThatThrownBy(() -> insert("REQ-1999-000002", "INCIDENT", "LOW", "LOW", "Description"))
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("CK_TICKET_REFERENCE");
    }

    @Test
    void the_description_holds_5000_characters_beyond_4000_bytes() {
        // 5,000 "é" take 10,000 bytes in UTF-8: too much for a VARCHAR2 in STANDARD mode.
        insert("INC-1999-000003", "INCIDENT", "LOW", "LOW", "é".repeat(5000));

        String tooLong = "é".repeat(5001);

        assertThatThrownBy(() -> insert("INC-1999-000004", "INCIDENT", "LOW", "LOW", tooLong))
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("CK_TICKET_DESCRIPTION");
    }

    @Test
    void the_priority_cannot_be_written() {
        insert("INC-1999-000005", "INCIDENT", "LOW", "LOW", "Description");
        var update = applicationJdbcClient.sql("UPDATE TICKET SET PRIORITY = 'P1' WHERE REFERENCE = 'INC-1999-000005'");

        // ORA-54017: UPDATE operation disallowed on virtual columns.
        assertThatThrownBy(update::update)
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("ORA-54017");
    }

    @Test
    void the_application_cannot_delete_a_ticket() {
        insert("INC-1999-000006", "INCIDENT", "LOW", "LOW", "Description");
        var delete = applicationJdbcClient.sql("DELETE FROM TICKET WHERE REFERENCE = 'INC-1999-000006'");

        assertThatThrownBy(delete::update)
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("ORA-41900");
    }

    private static final String FINGERPRINT = "0".repeat(64);

    @Test
    void several_tickets_of_the_same_person_without_key_are_accepted() {
        // The trap of a plain UNIQUE (CREATED_BY, IDEMPOTENCY_KEY): (sophie, NULL) twice.
        insertWithKey("INC-1999-000010", "sophie", null, null);
        insertWithKey("INC-1999-000011", "sophie", null, null);

        assertThat(count("CREATED_BY = 'sophie' AND REFERENCE IN ('INC-1999-000010', 'INC-1999-000011')"))
                .isEqualTo(2);
    }

    @Test
    void a_person_cannot_use_the_same_key_twice() {
        insertWithKey("INC-1999-000012", "sophie", "key-0001-abcd", FINGERPRINT);

        assertThatThrownBy(() -> insertWithKey("INC-1999-000013", "sophie", "key-0001-abcd", FINGERPRINT))
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("UK_TICKET_IDEMPOTENCY");
    }

    @Test
    void two_people_may_choose_the_same_key() {
        insertWithKey("INC-1999-000014", "sophie", "key-0002-abcd", FINGERPRINT);
        insertWithKey("INC-1999-000015", "karim", "key-0002-abcd", FINGERPRINT);

        assertThat(count("IDEMPOTENCY_KEY = 'key-0002-abcd'")).isEqualTo(2);
    }

    @Test
    void a_key_goes_with_its_fingerprint_and_has_a_safe_format() {
        assertThatThrownBy(() -> insertWithKey("INC-1999-000016", "sophie", "key-0003-abcd", null))
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("CK_TICKET_IDEMPOTENCY_PAIR");
        assertThatThrownBy(() -> insertWithKey("INC-1999-000017", "sophie", "short", FINGERPRINT))
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("CK_TICKET_IDEMPOTENCY_KEY");
        assertThatThrownBy(() -> insertWithKey("INC-1999-000018", "sophie", "key with spaces", FINGERPRINT))
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("CK_TICKET_IDEMPOTENCY_KEY");
    }

    @Test
    void the_history_can_only_grow() {
        insert("INC-1999-000020", "INCIDENT", "LOW", "LOW", "Description");
        addEvent("INC-1999-000020", "CREATED", "{\"status\": \"NEW\"}");
        var update = applicationJdbcClient.sql("UPDATE TICKET_EVENT SET ACTOR_ID = 'someone else'");
        var delete = applicationJdbcClient.sql("DELETE FROM TICKET_EVENT");

        // RG-09: the application account has no UPDATE and no DELETE on the history.
        assertThatThrownBy(update::update)
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("ORA-41900");
        assertThatThrownBy(delete::update)
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("ORA-41900");
        assertThat(applicationJdbcClient.sql("""
                                SELECT JSON_VALUE(e.DETAILS, '$.status') FROM TICKET_EVENT e
                                JOIN TICKET t ON t.ID = e.TICKET_ID WHERE t.REFERENCE = 'INC-1999-000020'
                                """).query(String.class).single()).isEqualTo("NEW");
    }

    @Test
    void the_details_of_an_event_must_be_valid_json() {
        insert("INC-1999-000021", "INCIDENT", "LOW", "LOW", "Description");

        assertThatThrownBy(() -> addEvent("INC-1999-000021", "CREATED", "{status: NEW"))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    void an_event_has_a_known_type() {
        insert("INC-1999-000022", "INCIDENT", "LOW", "LOW", "Description");

        assertThatThrownBy(() -> addEvent("INC-1999-000022", "RENAMED", null))
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("CK_TICKET_EVENT_TYPE");
    }

    private void addEvent(String reference, String type, String details) {
        applicationJdbcClient
                .sql("""
                        INSERT INTO TICKET_EVENT (TICKET_ID, EVENT_TYPE, VISIBILITY, ACTOR_ID, OCCURRED_AT, DETAILS)
                        VALUES ((SELECT ID FROM TICKET WHERE REFERENCE = :reference), :type, 'PUBLIC', 'sophie',
                                SYSTIMESTAMP, :details)
                        """)
                .param("reference", reference)
                .param("type", type)
                .param("details", details)
                .update();
    }

    private int count(String condition) {
        return applicationJdbcClient
                .sql("SELECT COUNT(*) FROM TICKET WHERE " + condition)
                .query(Integer.class)
                .single();
    }

    private void insertWithKey(String reference, String createdBy, String key, String fingerprint) {
        applicationJdbcClient
                .sql("""
                        INSERT INTO TICKET (REFERENCE, TICKET_TYPE, TITLE, DESCRIPTION, REQUESTER_ID, CREATED_BY,
                                            CATEGORY_ID, ASSIGNED_GROUP_ID, IMPACT, URGENCY, CREATED_AT,
                                            IDEMPOTENCY_KEY, REQUEST_FINGERPRINT)
                        VALUES (:reference, 'INCIDENT', 'Écran noir', 'Description', :createdBy, :createdBy,
                                (SELECT ID FROM CATEGORY WHERE CODE = 'HW_WORKSTATION'),
                                (SELECT ID FROM SUPPORT_GROUP WHERE CODE = 'WORKSTATION'),
                                'LOW', 'LOW', SYSTIMESTAMP, :key, :fingerprint)
                        """)
                .param("reference", reference)
                .param("createdBy", createdBy)
                .param("key", key)
                .param("fingerprint", fingerprint)
                .update();
    }

    private void insert(String reference, String type, String impact, String urgency, String description) {
        applicationJdbcClient
                .sql("""
                        INSERT INTO TICKET (REFERENCE, TICKET_TYPE, TITLE, DESCRIPTION, REQUESTER_ID, CREATED_BY,
                                            CATEGORY_ID, ASSIGNED_GROUP_ID, IMPACT, URGENCY, CREATED_AT)
                        VALUES (:reference, :type, 'Écran noir', :description, 'sophie', 'sophie',
                                (SELECT ID FROM CATEGORY WHERE CODE = 'HW_WORKSTATION'),
                                (SELECT ID FROM SUPPORT_GROUP WHERE CODE = 'WORKSTATION'),
                                :impact, :urgency, SYSTIMESTAMP)
                        """)
                .param("reference", reference)
                .param("type", type)
                .param("description", description)
                .param("impact", impact)
                .param("urgency", urgency)
                .update();
    }
}
