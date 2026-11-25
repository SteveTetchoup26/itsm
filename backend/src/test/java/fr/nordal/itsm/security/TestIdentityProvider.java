package fr.nordal.itsm.security;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;
import org.springframework.test.context.DynamicPropertyRegistry;

/**
 * Stands in for Keycloak in tests: owns a key pair, publishes its public key on a local HTTP
 * server (Keycloak's JWKS endpoint), and signs tokens shaped like Keycloak's. The application
 * then checks them with its real security chain. Started once per test JVM.
 */
public final class TestIdentityProvider {

    public static final String ISSUER = "http://keycloak.test/realms/nordal";

    private static final RSAKey KEY = newKey();
    private static final HttpServer JWKS_SERVER = startJwksServer();

    private TestIdentityProvider() {}

    /** Points the application to this provider, from a {@code @DynamicPropertySource} method. */
    public static void register(DynamicPropertyRegistry registry) {
        registry.add("ITSM_OIDC_ISSUER", () -> ISSUER);
        registry.add(
                "ITSM_OIDC_JWKS",
                () -> "http://127.0.0.1:" + JWKS_SERVER.getAddress().getPort() + "/certs");
    }

    /** A valid access token for Karim (USER, TECHNICIAN). */
    public static String token() {
        return token(claims -> claims);
    }

    /** Karim's token, with the claims changed by the test. */
    public static String token(UnaryOperator<JWTClaimsSet.Builder> change) {
        return sign(KEY, change);
    }

    /** Same claims and key id, signed by another key: a forged token. */
    public static String tokenSignedByAnotherKey() {
        return sign(newKey(), claims -> claims);
    }

    private static String sign(RSAKey key, UnaryOperator<JWTClaimsSet.Builder> change) {
        Instant now = Instant.now();
        var claims = new JWTClaimsSet.Builder()
                .issuer(ISSUER)
                .audience("itsm-backend")
                .subject("00000000-0000-4000-8000-000000000002")
                .issueTime(Date.from(now))
                .expirationTime(Date.from(now.plusSeconds(300)))
                .claim("preferred_username", "karim")
                .claim("name", "Karim Benali")
                .claim("email", "karim.benali@nordal.example")
                .claim("realm_access", Map.of("roles", List.of("TECHNICIAN", "USER", "offline_access")));
        var jwt = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(key.getKeyID()).build(),
                change.apply(claims).build());
        try {
            jwt.sign(new RSASSASigner(key));
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
        return jwt.serialize();
    }

    // Same key id for every key: a forged token cannot be told apart by its header.
    private static RSAKey newKey() {
        try {
            return new RSAKeyGenerator(2048).keyID("keycloak").generate();
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }

    private static HttpServer startJwksServer() {
        try {
            var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            byte[] jwks = new JWKSet(KEY.toPublicJWK()).toString().getBytes(StandardCharsets.UTF_8);
            server.createContext("/certs", exchange -> {
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, jwks.length);
                exchange.getResponseBody().write(jwks);
                exchange.close();
            });
            server.start();
            return server;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
