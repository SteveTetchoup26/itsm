package fr.nordal.itsm.ticket.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import fr.nordal.itsm.OracleIntegrationTest;
import fr.nordal.itsm.security.TestIdentityProvider;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

/** US-01 over HTTP: a person opens a ticket (functional specification §10, scenarios of US-01). */
class TicketApiIT extends OracleIntegrationTest {

    private static final String KARIM = "00000000-0000-4000-8000-000000000002";
    private static final String SOPHIE = "00000000-0000-4000-8000-000000000001";
    private static final String TITLE = "Test API : écran noir au démarrage";

    @LocalServerPort
    int port;

    @AfterEach
    void removeTestTickets() {
        ownerJdbcClient()
                .sql("DELETE FROM TICKET WHERE TITLE = :title")
                .param("title", TITLE)
                .update();
    }

    @Test
    void a_valid_incident_is_created_new_with_its_priority_reference_and_group() {
        // US-01: category "Poste de travail", impact "one person", urgency "blocking".
        Response response = post(TestIdentityProvider.token(), body(idOf("CATEGORY", "HW_WORKSTATION"), null, TITLE));

        assertThat(response.status()).isEqualTo(201);
        String reference = response.read("$.reference");
        assertThat(reference).matches("INC-\\d{4}-\\d{6}");
        assertThat(response.location()).endsWith("/api/v1/tickets/" + reference);
        assertThat(response.<String>read("$.status")).isEqualTo("NEW");
        assertThat(response.<String>read("$.priority")).isEqualTo("P3");
        assertThat(response.<Integer>read("$.assignedGroupId").longValue())
                .isEqualTo(idOf("SUPPORT_GROUP", "WORKSTATION"));
        assertThat(response.<String>read("$.requesterId")).isEqualTo(KARIM);
        assertThat(response.<String>read("$.createdBy")).isEqualTo(KARIM);
    }

    @Test
    void a_title_of_3_characters_is_refused_with_the_field_and_the_rule() {
        Response response = post(TestIdentityProvider.token(), body(idOf("CATEGORY", "HW_WORKSTATION"), null, "Abc"));

        assertThat(response.status()).isEqualTo(400);
        assertThat(response.<String>read("$.code")).isEqualTo("VALIDATION_FAILED");
        assertThat(response.<String>read("$.errors[0].field")).isEqualTo("title");
        assertThat(response.<String>read("$.errors[0].message")).contains("5 to 120 characters");
    }

    @Test
    void every_missing_answer_is_reported_at_once() {
        Response response = post(TestIdentityProvider.token(), "{}");

        assertThat(response.status()).isEqualTo(400);
        assertThat(response.<List<String>>read("$.errors[*].field"))
                .containsExactlyInAnyOrder("categoryId", "description", "impact", "title", "type", "urgency");
    }

    @Test
    void a_root_category_is_refused() {
        Response response = post(TestIdentityProvider.token(), body(idOf("CATEGORY", "HARDWARE"), null, TITLE));

        assertThat(response.status()).isEqualTo(400);
        assertThat(response.<String>read("$.errors[0].field")).isEqualTo("categoryId");
    }

    @Test
    void a_user_cannot_open_a_ticket_for_someone_else() {
        String sophie = TestIdentityProvider.token(claims -> claims.subject(SOPHIE)
                .claim("preferred_username", "sophie")
                .claim("realm_access", Map.of("roles", List.of("USER"))));

        Response response = post(sophie, body(idOf("CATEGORY", "HW_WORKSTATION"), KARIM, TITLE));

        assertThat(response.status()).isEqualTo(403);
        assertThat(response.<String>read("$.code")).isEqualTo("FORBIDDEN");
    }

    @Test
    void requires_an_authenticated_user() {
        Response response = post(null, body(idOf("CATEGORY", "HW_WORKSTATION"), null, TITLE));

        assertThat(response.status()).isEqualTo(401);
    }

    private static String body(long categoryId, String requesterId, String title) {
        return """
                {"type": "INCIDENT", "title": "%s",
                 "description": "L'écran reste noir après le logo du fabricant.",
                 "categoryId": %d, "impact": "LOW", "urgency": "HIGH", "requesterId": %s}
                """.formatted(title, categoryId, requesterId == null ? "null" : "\"" + requesterId + "\"");
    }

    private Response post(String token, String json) {
        return RestClient.create("http://localhost:" + port)
                .post()
                .uri("/api/v1/tickets")
                .contentType(MediaType.APPLICATION_JSON)
                .headers(headers -> {
                    if (token != null) {
                        headers.setBearerAuth(token);
                    }
                })
                .body(json)
                .exchange((request, response) -> new Response(
                        response.getStatusCode().value(),
                        response.getHeaders().getFirst(HttpHeaders.LOCATION),
                        new String(response.getBody().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8)));
    }

    private static long idOf(String table, String code) {
        return ownerJdbcClient()
                .sql("SELECT ID FROM " + table + " WHERE CODE = :code")
                .param("code", code)
                .query(Long.class)
                .single();
    }

    record Response(int status, String location, String body) {
        <T> T read(String path) {
            return JsonPath.read(body, path);
        }
    }
}
