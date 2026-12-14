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
