package fr.nordal.itsm.referential;

import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.media.Schema.RequiredMode;
import java.util.List;

/**
 * An active category, with the group a new ticket of this category goes to. A root lists its
 * active subcategories; a subcategory has none (two levels).
 */
@Schema(name = "Category")
record CategoryResponse(
        @Schema(requiredMode = RequiredMode.REQUIRED) long id,

        @Schema(requiredMode = RequiredMode.REQUIRED, example = "NET_VPN")
        String code,

        @Schema(requiredMode = RequiredMode.REQUIRED, example = "VPN")
        String label,

        @Schema(
                requiredMode = RequiredMode.REQUIRED,
                description = "Own default group, or the one of its root category")
        SupportGroupSummary defaultGroup,

        @Schema(requiredMode = RequiredMode.REQUIRED) List<CategoryResponse> subcategories) {

    @Schema(name = "SupportGroupSummary")
    record SupportGroupSummary(
            @Schema(requiredMode = RequiredMode.REQUIRED) long id,

            @Schema(requiredMode = RequiredMode.REQUIRED, example = "NETWORK_TELECOM")
            String code,

            @Schema(requiredMode = RequiredMode.REQUIRED, example = "Réseau et télécom")
            String label) {}
}
