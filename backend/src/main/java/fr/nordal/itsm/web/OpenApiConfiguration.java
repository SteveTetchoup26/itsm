package fr.nordal.itsm.web;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.ArraySchema;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.IntegerSchema;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import java.util.List;
import org.springdoc.core.customizers.GlobalOpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Description of the API in the generated OpenAPI contract (ADR-008). Nothing here changes with
 * each build (no application version, no host name): the versioned file only changes when the
 * API does.
 */
@Configuration
class OpenApiConfiguration {

    private static final String BEARER = "bearer-jwt";

    private static final String PROBLEM = "Problem";

    /**
     * Every operation may answer with an error: a Problem Details body (ADR-008). Runs after the
     * generation, which rebuilds the schemas from the code and drops one added beforehand.
     */
    @Bean
    GlobalOpenApiCustomizer problemResponses() {
        return openApi -> {
            openApi.getComponents().addSchemas(PROBLEM, problemSchema());
            addProblemResponses(openApi);
        };
    }

    private static void addProblemResponses(OpenAPI openApi) {
        openApi.getPaths()
                .values()
                .forEach(path -> path.readOperations()
                        .forEach(operation -> operation
                                .getResponses()
                                .addApiResponse(
                                        "default",
                                        new ApiResponse()
                                                .description("Error: Problem Details with a stable code")
                                                .content(new Content()
                                                        .addMediaType(
                                                                "application/problem+json",
                                                                new MediaType()
                                                                        .schema(new Schema<>()
                                                                                .$ref("#/components/schemas/"
                                                                                        + PROBLEM)))))));
    }

    @Bean
    OpenAPI itsmOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("Nordal ITSM API")
                        .version("v1")
                        .description("Incidents and IT requests of Nordal Industries. Errors: Problem Details"
                                + " (RFC 9457) with a stable \"code\" property (ADR-008)."))
                // Relative: the same contract describes every environment.
                .servers(List.of(new Server().url("/")))
                .components(new Components()
                        .addSecuritySchemes(
                                BEARER,
                                new SecurityScheme()
                                        .type(SecurityScheme.Type.HTTP)
                                        .scheme("bearer")
                                        .bearerFormat("JWT")
                                        .description("Access token issued by Keycloak, realm nordal (ADR-007).")))
                .addSecurityItem(new SecurityRequirement().addList(BEARER));
    }

    private static Schema<Object> problemSchema() {
        var fieldError = new ObjectSchema()
                .addProperty("field", new StringSchema().description("Invalid field or parameter"))
                .addProperty("code", new StringSchema().description("Broken constraint: NotBlank, Size..."))
                .addProperty("message", new StringSchema().description("For developers, in English"));
        return new ObjectSchema()
                .description("RFC 9457 Problem Details, completed with a stable code (ADR-008)")
                .addProperty("type", new StringSchema().format("uri"))
                .addProperty("title", new StringSchema())
                .addProperty("status", new IntegerSchema())
                .addProperty("detail", new StringSchema().description("For developers, in English"))
                .addProperty("instance", new StringSchema())
                .addProperty(
                        "code",
                        new StringSchema()
                                .description("Stable code, the only field a client decides on"
                                        + " (VALIDATION_FAILED, NOT_FOUND...)"))
                .addProperty("errors", new ArraySchema().items(fieldError).description("Validation errors only"))
                .required(List.of("type", "title", "status", "code"));
    }
}
