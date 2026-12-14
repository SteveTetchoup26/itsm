package fr.nordal.itsm.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.Date;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

/**
 * The real security chain of the application (signature, issuer, audience, expiry), without
 * Keycloak: {@link TestIdentityProvider} signs the tokens, valid or tampered with.
 */
@WebMvcTest(MeController.class)
@Import({SecurityConfiguration.class, JwtCurrentUserProvider.class})
class JwtAuthenticationTest {

    @DynamicPropertySource
    static void identityProvider(DynamicPropertyRegistry registry) {
        TestIdentityProvider.register(registry);
    }

    @Autowired
    MockMvcTester mvc;

    @Test
    void me_returns_the_user_described_by_a_valid_token() {
        assertThat(mvc.get().uri("/api/v1/me").header(HttpHeaders.AUTHORIZATION, bearer(TestIdentityProvider.token())))
                .hasStatusOk()
                .bodyJson()
                .isStrictlyEqualTo("""
                        {"id": "00000000-0000-4000-8000-000000000002", "username": "karim",
                         "name": "Karim Benali", "email": "karim.benali@nordal.example",
                         "roles": ["USER", "TECHNICIAN"]}
                        """);
    }

    @Test
    void a_request_with_a_bearer_token_needs_no_csrf_token() {
        // 405: the request went through the security chain and reached Spring MVC (403 would be CSRF).
        assertThat(mvc.post().uri("/api/v1/me").header(HttpHeaders.AUTHORIZATION, bearer(TestIdentityProvider.token())))
                .hasStatus(HttpStatus.METHOD_NOT_ALLOWED);
    }

    @Test
    void a_state_changing_request_with_a_cookie_and_no_bearer_token_still_needs_a_csrf_token() {
        // What a forged form would send: the browser adds the cookies of the site by itself.
        assertThat(mvc.post().uri("/api/v1/me").header(HttpHeaders.COOKIE, "SESSION=abc"))
                .hasStatus(HttpStatus.FORBIDDEN);
    }

    @Test
    void a_state_changing_request_without_any_credential_must_authenticate() {
        // No cookie, no token: nothing for a CSRF attack to use; the client is told to authenticate.
        assertThat(mvc.post().uri("/api/v1/me")).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void no_token_is_refused() {
        assertThat(mvc.get().uri("/api/v1/me")).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void a_token_signed_by_another_key_is_refused() {
        assertRefused(TestIdentityProvider.tokenSignedByAnotherKey());
    }

    @Test
    void a_token_from_another_issuer_is_refused() {
        assertRefused(TestIdentityProvider.token(claims -> claims.issuer("http://keycloak.test/realms/other")));
    }

    @Test
    void a_token_issued_for_another_application_is_refused() {
        assertRefused(TestIdentityProvider.token(claims -> claims.audience("another-backend")));
    }

    @Test
    void an_expired_token_is_refused() {
        Instant tenMinutesAgo = Instant.now().minusSeconds(600);
        assertRefused(TestIdentityProvider.token(claims ->
                claims.issueTime(Date.from(tenMinutesAgo)).expirationTime(Date.from(tenMinutesAgo.plusSeconds(300)))));
    }

    private void assertRefused(String token) {
        assertThat(mvc.get().uri("/api/v1/me").header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .hasStatus(HttpStatus.UNAUTHORIZED);
    }

    private static String bearer(String token) {
        return "Bearer " + token;
    }
}
