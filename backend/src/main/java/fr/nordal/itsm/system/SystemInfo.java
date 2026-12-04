package fr.nordal.itsm.system;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Technical information used by smoke tests after each deployment. Every property is always
 * present in the response (possibly null), as the OpenAPI contract states (ADR-008).
 */
public record SystemInfo(
        @Schema(
                requiredMode = REQUIRED,
                types = {"string", "null"},
                description = "Null when the database is down")
        String application,

        @Schema(requiredMode = REQUIRED) String version,

        @Schema(
                requiredMode = REQUIRED,
                types = {"string", "null"},
                description = "Null when the database is down")
        String schemaVersion,

        @Schema(requiredMode = REQUIRED) DatabaseStatus database) {

    public enum DatabaseStatus {
        UP,
        DOWN
    }
}
