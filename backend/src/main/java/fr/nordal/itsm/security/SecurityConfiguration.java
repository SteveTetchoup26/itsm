package fr.nordal.itsm.security;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.web.BearerTokenAuthenticationEntryPoint;
import org.springframework.security.oauth2.server.resource.web.access.BearerTokenAccessDeniedHandler;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.web.servlet.HandlerExceptionResolver;

@Configuration
class SecurityConfiguration {

    @Bean
    SecurityFilterChain securityFilterChain(
            HttpSecurity http, @Qualifier("handlerExceptionResolver") HandlerExceptionResolver errors) {
        // Security errors get the same Problem Details body as any other error (ADR-008): the
        // standard bearer handlers set the status and the WWW-Authenticate header, then the
        // exception goes to Spring MVC's error handling, which writes the body.
        var bearerEntryPoint = new BearerTokenAuthenticationEntryPoint();
        var bearerAccessDenied = new BearerTokenAccessDeniedHandler();
        AuthenticationEntryPoint entryPoint = (request, response, exception) -> {
            bearerEntryPoint.commence(request, response, exception);
            errors.resolveException(request, response, null, exception);
        };
        AccessDeniedHandler accessDenied = (request, response, exception) -> {
            bearerAccessDenied.handle(request, response, exception);
            errors.resolveException(request, response, null, exception);
        };
        return http.authorizeHttpRequests(requests -> requests
                        // Probes (Compose health checks) and smoke tests run without a user.
                        .requestMatchers("/actuator/health/**")
                        .permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/system/info")
                        .permitAll()
                        // API documentation, enabled locally only (ITSM_API_DOCS_ENABLED, ADR-008).
                        .requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html")
                        .permitAll()
                        // Closed by default: a new endpoint is protected unless listed above.
                        .anyRequest()
                        .authenticated())
                .oauth2ResourceServer(
                        server -> server.jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter()))
                                .authenticationEntryPoint(entryPoint)
                                .accessDeniedHandler(accessDenied))
                .exceptionHandling(handling ->
                        handling.authenticationEntryPoint(entryPoint).accessDeniedHandler(accessDenied))
                // No HTTP session: each request is authenticated by its token alone.
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                // CSRF stays on. The attack relies on credentials the browser adds by itself (cookies);
                // a bearer token is added by our code only, so requests carrying one need no CSRF token.
                // Neither does a request without any cookie: it carries no credential at all, and must
                // get a 401 (authenticate) rather than a 403 from the CSRF filter (decision of 2026-12-14).
                .csrf(csrf -> csrf.ignoringRequestMatchers(
                        SecurityConfiguration::carriesBearerToken, SecurityConfiguration::carriesNoCookie))
                .build();
    }

    private static boolean carriesNoCookie(HttpServletRequest request) {
        return request.getHeader(HttpHeaders.COOKIE) == null;
    }

    private static boolean carriesBearerToken(HttpServletRequest request) {
        String authorization = request.getHeader(HttpHeaders.AUTHORIZATION);
        return authorization != null && authorization.regionMatches(true, 0, "Bearer ", 0, 7);
    }

    // The authentication name stays the "sub" claim (stable identifier); authorities come from the realm roles.
    private static JwtAuthenticationConverter jwtAuthenticationConverter() {
        var converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(new KeycloakRealmRoleConverter());
        return converter;
    }
}
