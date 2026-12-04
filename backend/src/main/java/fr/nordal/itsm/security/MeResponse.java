package fr.nordal.itsm.security;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

import fr.nordal.itsm.shared.CurrentUser;
import fr.nordal.itsm.shared.Role;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.Set;

/**
 * Response of GET /api/v1/me: the API's own type, so that the contract (ADR-008) does not depend
 * on the internal CurrentUser. Every property is always present: removing one is a breaking
 * change, detected against main by the CI.
 */
@Schema(name = "CurrentUser", description = "The user behind the access token")
record MeResponse(
        @Schema(requiredMode = REQUIRED, description = "Stable identifier: the sub claim of the token")
        String id,

        @Schema(requiredMode = REQUIRED) String username,

        @Schema(
                requiredMode = REQUIRED,
                types = {"string", "null"})
        String name,

        @Schema(
                requiredMode = REQUIRED,
                types = {"string", "null"})
        String email,

        @Schema(requiredMode = REQUIRED) Set<Role> roles) {

    static MeResponse of(CurrentUser user) {
        return new MeResponse(user.id(), user.username(), user.name(), user.email(), user.roles());
    }
}
