package fr.nordal.itsm.ticket.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import fr.nordal.itsm.OracleIntegrationTest;
import fr.nordal.itsm.security.TestIdentityProvider;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.web.client.RestClient;

/**
 * US-02 over HTTP: the three scenarios of issue #85. Tickets are inserted directly, with chosen
 * people, statuses and dates (year 1991: no real ticket has it), and removed by the schema owner.
 */
class MyTicketsApiIT extends OracleIntegrationTest {

    private static final String ANNE = "it-list-anne";
    private static final String BRUNO = "it-list-bruno";
    private static final String CAMILLE = "it-list-camille";
    private static final Instant T0 = Instant.parse("2026-09-01T08:00:00Z");

    @LocalServerPort
    int port;

    private int nextNumber = 1;

    @AfterEach
    void removeTestTickets() {
        ownerJdbcClient()
                .sql("DELETE FROM TICKET WHERE REFERENCE LIKE '%-1991-%'")
                .update();
    }

    @Test
    void i_only_see_the_tickets_i_requested_or_created() {
        String annes = insert(ANNE, ANNE, "NEW", T0);
        String brunos = insert(BRUNO, BRUNO, "NEW", T0);
        // Anne opened one for Camille: both of them see it (RG-12: requester or creator).
        String forCamille = insert(CAMILLE, ANNE, "NEW", T0.plusSeconds(60));

        assertThat(references(get(ANNE, ""))).containsExactly(forCamille, annes);
        assertThat(references(get(CAMILLE, ""))).containsExactly(forCamille);
        assertThat(references(get(BRUNO, ""))).containsExactly(brunos).doesNotContain(annes, forCamille);
    }

    @Test
    void filtered_on_new_and_sorted_newest_first() {
        String oldNew = insert(ANNE, ANNE, "NEW", T0);
        insert(ANNE, ANNE, "ASSIGNED", T0.plus(1, ChronoUnit.DAYS));
        String recentNew = insert(ANNE, ANNE, "NEW", T0.plus(2, ChronoUnit.DAYS));

        assertThat(references(get(ANNE, "?status=NEW&sort=createdAt,desc"))).containsExactly(recentNew, oldNew);
        assertThat(references(get(ANNE, "?status=NEW&sort=createdAt,asc"))).containsExactly(oldNew, recentNew);
    }

    @Test
    void page_2_of_size_10_among_25_tickets() {
        for (int i = 0; i < 25; i++) {
            insert(ANNE, ANNE, "NEW", T0.plusSeconds(i));
        }

        String page = get(ANNE, "?page=1&size=10");

        assertThat(JsonPath.<List<String>>read(page, "$.content[*].reference")).hasSize(10);
        assertThat(JsonPath.<Integer>read(page, "$.totalElements")).isEqualTo(25);
        assertThat(JsonPath.<Integer>read(page, "$.page")).isEqualTo(1);
        assertThat(JsonPath.<Integer>read(page, "$.size")).isEqualTo(10);
        // Newest first by default: page 2 holds the 11th to the 20th newest.
        assertThat(JsonPath.<String>read(page, "$.content[0].reference")).isEqualTo("INC-1991-000015");
    }

    @Test
    void a_wrong_parameter_is_a_validation_error() {
        assertThat(status(ANNE, "?size=101")).isEqualTo(400);
        assertThat(status(ANNE, "?page=-1")).isEqualTo(400);
        assertThat(status(ANNE, "?sort=title,asc")).isEqualTo(400);
        assertThat(status(ANNE, "?status=UNKNOWN")).isEqualTo(400);
    }

    private String insert(String requester, String creator, String status, Instant createdAt) {
        String reference = "INC-1991-%06d".formatted(nextNumber++);
        ownerJdbcClient()
                .sql("""
                        INSERT INTO TICKET (REFERENCE, TICKET_TYPE, TITLE, DESCRIPTION, REQUESTER_ID, CREATED_BY,
                                            CATEGORY_ID, ASSIGNED_GROUP_ID, IMPACT, URGENCY, STATUS, CREATED_AT)
                        VALUES (:reference, 'INCIDENT', 'Ticket de liste', 'Description', :requester, :creator,
                                (SELECT ID FROM CATEGORY WHERE CODE = 'HW_WORKSTATION'),
                                (SELECT ID FROM SUPPORT_GROUP WHERE CODE = 'WORKSTATION'),
                                'LOW', 'LOW', :status, :createdAt)
                        """)
                .param("reference", reference)
                .param("requester", requester)
                .param("creator", creator)
                .param("status", status)
                .param("createdAt", java.time.OffsetDateTime.ofInstant(createdAt, java.time.ZoneOffset.UTC))
                .update();
        return reference;
    }

    private String get(String person, String query) {
        return RestClient.create("http://localhost:" + port)
                .get()
                .uri("/api/v1/tickets" + query)
                .headers(headers -> headers.setBearerAuth(tokenOf(person)))
                .retrieve()
                .body(String.class);
    }

    private int status(String person, String query) {
        return RestClient.create("http://localhost:" + port)
                .get()
                .uri("/api/v1/tickets" + query)
                .headers(headers -> headers.setBearerAuth(tokenOf(person)))
                .exchange((request, response) -> {
                    new String(response.getBody().readAllBytes(), StandardCharsets.UTF_8);
                    return response.getStatusCode().value();
                });
    }

    private static List<String> references(String page) {
        return JsonPath.read(page, "$.content[*].reference");
    }

    private static String tokenOf(String person) {
        return TestIdentityProvider.token(claims -> claims.subject(person)
                .claim("preferred_username", person)
                .claim("realm_access", Map.of("roles", List.of("USER"))));
    }
}
