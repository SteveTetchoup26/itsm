package fr.nordal.itsm.web;

import static org.assertj.core.api.Assertions.assertThat;

import fr.nordal.itsm.security.TestIdentityProvider;
import fr.nordal.itsm.shared.IdempotencyKeyReusedException;
import fr.nordal.itsm.shared.InvalidValueException;
import fr.nordal.itsm.shared.OperationNotAllowedException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * ADR-008: every error, whoever raises it (validation, Spring MVC, Spring Security, a bug), is an
 * application/problem+json response with a stable code, and never shows technical details.
 */
@WebMvcTest(
        controllers = ApiErrorsTest.ProbeController.class,
        // The real security chain of the application, as in production.
        includeFilters = @ComponentScan.Filter(type = FilterType.REGEX, pattern = "fr\\.nordal\\.itsm\\.security\\..*"))
// Nested classes of a test are left out of component scanning: the probe is imported explicitly.
@Import(ApiErrorsTest.ProbeController.class)
class ApiErrorsTest {

    private static final String TYPES = "https://itsm-nordal.duckdns.org/errors/";

    @DynamicPropertySource
    static void identityProvider(DynamicPropertyRegistry registry) {
        TestIdentityProvider.register(registry);
    }

    @Autowired
    MockMvcTester mvc;

    @Test
    void invalid_request_lists_each_field_and_the_rule_it_breaks() {
        var response = mvc.post()
                .uri("/api/v1/probe")
                .header(HttpHeaders.AUTHORIZATION, bearer())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\": \"abc\", \"category\": \" \"}")
                .exchange();

        assertThat(response).hasStatus(HttpStatus.BAD_REQUEST).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(response).bodyJson().isLenientlyEqualTo("""
                        {"type": "%svalidation-failed", "title": "Validation failed", "status": 400,
                         "code": "VALIDATION_FAILED", "instance": "/api/v1/probe",
                         "errors": [{"field": "category", "code": "NotBlank"},
                                    {"field": "title", "code": "Size"}]}
                        """.formatted(TYPES));
    }

    @Test
    void malformed_json_is_a_bad_request() {
        assertProblem(
                mvc.post()
                        .uri("/api/v1/probe")
                        .header(HttpHeaders.AUTHORIZATION, bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\": "),
                HttpStatus.BAD_REQUEST,
                "BAD_REQUEST");
    }

    @Test
    void missing_token_is_a_problem_and_keeps_the_bearer_challenge() {
        var response = mvc.get().uri("/api/v1/probe/failure").exchange();

        assertProblem(response, HttpStatus.UNAUTHORIZED, "UNAUTHORIZED");
        assertThat(response).headers().containsHeader(HttpHeaders.WWW_AUTHENTICATE);
    }

    @Test
    void invalid_token_is_a_problem() {
        assertProblem(
                mvc.get()
                        .uri("/api/v1/probe/failure")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + TestIdentityProvider.tokenSignedByAnotherKey()),
                HttpStatus.UNAUTHORIZED,
                "UNAUTHORIZED");
    }

    @Test
    void access_denied_is_a_problem() {
        // Refused by the CSRF filter: a cookie, no bearer token and no CSRF token (a forged form).
        assertProblem(
                mvc.post().uri("/api/v1/probe").header(HttpHeaders.COOKIE, "SESSION=abc"),
                HttpStatus.FORBIDDEN,
                "FORBIDDEN");
    }

    @Test
    void unknown_route_is_a_problem() {
        var response = mvc.get()
                .uri("/api/v1/nothing-here")
                .header(HttpHeaders.AUTHORIZATION, bearer())
                .exchange();

        assertProblem(response, HttpStatus.NOT_FOUND, "NOT_FOUND");
        assertThat(response).bodyJson().extractingPath("$.detail").isEqualTo("No endpoint GET /api/v1/nothing-here.");
    }

    @Test
    void wrong_method_is_a_problem() {
        assertProblem(
                mvc.delete().uri("/api/v1/probe").header(HttpHeaders.AUTHORIZATION, bearer()),
                HttpStatus.METHOD_NOT_ALLOWED,
                "METHOD_NOT_ALLOWED");
    }

    @Test
    void unexpected_failure_is_a_problem_without_technical_details() {
        var response = mvc.get()
                .uri("/api/v1/probe/failure")
                .header(HttpHeaders.AUTHORIZATION, bearer())
                .exchange();

        assertProblem(response, HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR");
        assertThat(response).bodyText().doesNotContain("ORA-", "SECRET_TABLE", "IllegalStateException", "fr.nordal");
    }

    @Test
    void a_business_rule_is_reported_like_a_validation_error() {
        var response = mvc.get()
                .uri("/api/v1/probe/rule")
                .header(HttpHeaders.AUTHORIZATION, bearer())
                .exchange();

        assertProblem(response, HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");
        assertThat(response).bodyJson().isLenientlyEqualTo("""
                {"errors": [{"field": "title", "code": "Invalid",
                             "message": "The title must have 5 to 120 characters"}]}
                """);
    }

    @Test
    void a_missing_right_is_forbidden_with_its_reason() {
        var response = mvc.get()
                .uri("/api/v1/probe/forbidden")
                .header(HttpHeaders.AUTHORIZATION, bearer())
                .exchange();

        assertProblem(response, HttpStatus.FORBIDDEN, "FORBIDDEN");
        assertThat(response).bodyJson().extractingPath("$.detail").asString().contains("on behalf of someone else");
    }

    @Test
    void a_reused_idempotency_key_is_unprocessable() {
        assertProblem(
                mvc.get().uri("/api/v1/probe/reused-key").header(HttpHeaders.AUTHORIZATION, bearer()),
                HttpStatus.UNPROCESSABLE_CONTENT,
                "IDEMPOTENCY_KEY_REUSED");
    }

    private void assertProblem(MockMvcTester.MockMvcRequestBuilder request, HttpStatus status, String code) {
        assertProblem(request.exchange(), status, code);
    }

    // The request runs once: each assertThat on a request builder would send it again.
    private void assertProblem(MvcTestResult response, HttpStatus status, String code) {
        assertThat(response).hasStatus(status).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(response).bodyJson().isLenientlyEqualTo("""
                        {"type": "%s%s", "status": %d, "code": "%s"}
                        """.formatted(
                        TYPES, code.toLowerCase().replace('_', '-'), status.value(), code));
    }

    private static String bearer() {
        return "Bearer " + TestIdentityProvider.token();
    }

    record ProbeRequest(
            @NotBlank String category,
            @Size(min = 5, max = 120) String title) {}

    /** Test-only endpoints that produce the errors under test. */
    @RestController
    static class ProbeController {

        @PostMapping("/api/v1/probe")
        String create(@Valid @RequestBody ProbeRequest request) {
            return "created";
        }

        @GetMapping("/api/v1/probe/rule")
        String rule() {
            throw new InvalidValueException("title", "The title must have 5 to 120 characters");
        }

        @GetMapping("/api/v1/probe/forbidden")
        String forbidden() {
            throw new OperationNotAllowedException(
                    "Only technicians and managers open a ticket on behalf of someone else");
        }

        @GetMapping("/api/v1/probe/reused-key")
        String reusedKey() {
            throw new IdempotencyKeyReusedException();
        }

        @GetMapping("/api/v1/probe/failure")
        String failure() {
            throw new IllegalStateException("ORA-00942: table or view SECRET_TABLE does not exist");
        }
    }
}
