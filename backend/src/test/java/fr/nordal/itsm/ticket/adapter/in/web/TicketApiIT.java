package fr.nordal.itsm.ticket.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import fr.nordal.itsm.OracleIntegrationTest;
import fr.nordal.itsm.security.TestIdentityProvider;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;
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
        // The history first: its foreign key forbids removing a ticket that still has events.
        ownerJdbcClient()
                .sql("DELETE FROM TICKET_EVENT WHERE TICKET_ID IN (SELECT ID FROM TICKET WHERE TITLE LIKE :title)")
                .param("title", TITLE + "%")
                .update();
        ownerJdbcClient()
                .sql("DELETE FROM TICKET WHERE TITLE LIKE :title")
                .param("title", TITLE + "%")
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

    @Test
    void a_replayed_request_returns_the_first_ticket() {
        String key = UUID.randomUUID().toString();
        String json = body(idOf("CATEGORY", "HW_WORKSTATION"), null, TITLE);

        Response first = post(TestIdentityProvider.token(), json, key);
        Response replay = post(TestIdentityProvider.token(), json, key);

        assertThat(first.status()).isEqualTo(201);
        assertThat(first.replayed()).isNull();
        assertThat(replay.status()).isEqualTo(201);
        assertThat(replay.replayed()).isEqualTo("true");
        assertThat(replay.<String>read("$.reference")).isEqualTo(first.read("$.reference"));
        assertThat(ticketsWithKey(key)).isEqualTo(1);
    }

    @Test
    void the_same_key_with_another_content_is_refused() {
        String key = UUID.randomUUID().toString();
        long category = idOf("CATEGORY", "HW_WORKSTATION");
        post(TestIdentityProvider.token(), body(category, null, TITLE), key);

        Response other = post(TestIdentityProvider.token(), body(category, null, TITLE + " (bis)"), key);

        assertThat(other.status()).isEqualTo(422);
        assertThat(other.<String>read("$.code")).isEqualTo("IDEMPOTENCY_KEY_REUSED");
        assertThat(ticketsWithKey(key)).isEqualTo(1);
    }

    @Test
    void a_malformed_key_is_a_validation_error() {
        Response response =
                post(TestIdentityProvider.token(), body(idOf("CATEGORY", "HW_WORKSTATION"), null, TITLE), "bad key");

        assertThat(response.status()).isEqualTo(400);
        assertThat(response.<String>read("$.errors[0].field")).isEqualTo("Idempotency-Key");
    }

    @Test
    void simultaneous_requests_with_the_same_key_create_one_ticket() throws Exception {
        // A double click, or a retry sent before the first answer: both get the same ticket.
        String key = UUID.randomUUID().toString();
        String json = body(idOf("CATEGORY", "HW_WORKSTATION"), null, TITLE);
        String token = TestIdentityProvider.token();

        List<Response> responses;
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var futures = IntStream.range(0, 5)
                    .mapToObj(i -> executor.submit(() -> post(token, json, key)))
                    .toList();
            responses = new java.util.ArrayList<>();
            for (var future : futures) {
                responses.add(future.get());
            }
        }

        assertThat(responses).extracting(Response::status).containsOnly(201);
        assertThat(responses)
                .extracting(r -> r.<String>read("$.reference"))
                .containsOnly(responses.getFirst().<String>read("$.reference"));
        assertThat(responses).filteredOn(r -> r.replayed() == null).hasSize(1);
        assertThat(ticketsWithKey(key)).isEqualTo(1);
    }

    private static int ticketsWithKey(String key) {
        return ownerJdbcClient()
                .sql("SELECT COUNT(*) FROM TICKET WHERE IDEMPOTENCY_KEY = :key")
                .param("key", key)
                .query(Integer.class)
                .single();
    }

    @Test
    void the_requester_reads_the_detail_and_the_creation_event() {
        // US-03: Karim (technician) opens a ticket for Sophie; she reads it.
        Response created = post(TestIdentityProvider.token(), body(idOf("CATEGORY", "HW_WORKSTATION"), SOPHIE, TITLE));
        String reference = created.read("$.reference");

        Response detail = get(sophie(), "/api/v1/tickets/" + reference);

        assertThat(detail.status()).isEqualTo(200);
        assertThat(detail.<String>read("$.ticket.reference")).isEqualTo(reference);
        assertThat(detail.<String>read("$.ticket.requesterId")).isEqualTo(SOPHIE);
        assertThat(detail.<List<String>>read("$.history[*].type")).containsExactly("CREATED");
        assertThat(detail.<String>read("$.history[0].actorId")).isEqualTo(KARIM);
        assertThat(detail.<String>read("$.history[0].details.status")).isEqualTo("NEW");
        assertThat(detail.<String>read("$.history[0].details.priority")).isEqualTo("P3");
    }

    @Test
    void a_ticket_of_someone_else_is_not_found_like_a_ticket_that_does_not_exist() {
        Response created = post(TestIdentityProvider.token(), body(idOf("CATEGORY", "HW_WORKSTATION"), null, TITLE));
        String reference = created.read("$.reference");

        Response forSophie = get(sophie(), "/api/v1/tickets/" + reference);
        Response unknown = get(sophie(), "/api/v1/tickets/INC-2026-999999");

        assertThat(forSophie.status()).isEqualTo(404);
        assertThat(forSophie.<String>read("$.code")).isEqualTo("NOT_FOUND");
        // Same status, same code, same shape: nothing tells an existing ticket apart.
        assertThat(unknown.status()).isEqualTo(404);
        assertThat(unknown.<String>read("$.code")).isEqualTo("NOT_FOUND");
    }

    private static String sophie() {
        return TestIdentityProvider.token(claims -> claims.subject(SOPHIE)
                .claim("preferred_username", "sophie")
                .claim("realm_access", Map.of("roles", List.of("USER"))));
    }

    private Response get(String token, String path) {
        return RestClient.create("http://localhost:" + port)
                .get()
                .uri(path)
                .headers(headers -> headers.setBearerAuth(token))
                .exchange((request, response) -> new Response(
                        response.getStatusCode().value(),
                        response.getHeaders().getFirst(HttpHeaders.LOCATION),
                        response.getHeaders().getFirst("Idempotent-Replayed"),
                        new String(response.getBody().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8)));
    }

    private static String body(long categoryId, String requesterId, String title) {
        return """
                {"type": "INCIDENT", "title": "%s",
                 "description": "L'écran reste noir après le logo du fabricant.",
                 "categoryId": %d, "impact": "LOW", "urgency": "HIGH", "requesterId": %s}
                """.formatted(title, categoryId, requesterId == null ? "null" : "\"" + requesterId + "\"");
    }

    private Response post(String token, String json) {
        return post(token, json, null);
    }

    private Response post(String token, String json, String idempotencyKey) {
        return RestClient.create("http://localhost:" + port)
                .post()
                .uri("/api/v1/tickets")
                .contentType(MediaType.APPLICATION_JSON)
                .headers(headers -> {
                    if (token != null) {
                        headers.setBearerAuth(token);
                    }
                    if (idempotencyKey != null) {
                        headers.set("Idempotency-Key", idempotencyKey);
                    }
                })
                .body(json)
                .exchange((request, response) -> new Response(
                        response.getStatusCode().value(),
                        response.getHeaders().getFirst(HttpHeaders.LOCATION),
                        response.getHeaders().getFirst("Idempotent-Replayed"),
                        new String(response.getBody().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8)));
    }

    private static long idOf(String table, String code) {
        return ownerJdbcClient()
                .sql("SELECT ID FROM " + table + " WHERE CODE = :code")
                .param("code", code)
                .query(Long.class)
                .single();
    }

    record Response(int status, String location, String replayed, String body) {
        <T> T read(String path) {
            return JsonPath.read(body, path);
        }
    }
}
