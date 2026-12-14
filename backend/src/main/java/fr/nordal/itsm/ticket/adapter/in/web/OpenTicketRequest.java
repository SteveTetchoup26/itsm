package fr.nordal.itsm.ticket.adapter.in.web;

import fr.nordal.itsm.ticket.domain.CategoryId;
import fr.nordal.itsm.ticket.domain.Description;
import fr.nordal.itsm.ticket.domain.Impact;
import fr.nordal.itsm.ticket.domain.OpenTicket;
import fr.nordal.itsm.ticket.domain.TicketType;
import fr.nordal.itsm.ticket.domain.Title;
import fr.nordal.itsm.ticket.domain.Urgency;
import fr.nordal.itsm.ticket.domain.UserId;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * What a person answers when opening a ticket. Only presence is checked here, so that every missing
 * answer is reported at once; the rules themselves (lengths, active subcategory) belong to the
 * domain and come back as the same validation error. No priority: it is computed (RG-01).
 */
@Schema(name = "OpenTicketRequest")
record OpenTicketRequest(
        @NotNull TicketType type,

        @NotBlank @Schema(description = "5 to 120 characters", example = "Écran noir au démarrage")
        String title,

        @NotBlank @Schema(description = "5,000 characters at most")
        String description,

        @NotNull @Schema(description = "An active subcategory, from GET /api/v1/categories")
        Long categoryId,

        @NotNull @Schema(description = "How many people are affected")
        Impact impact,

        @NotNull @Schema(description = "Can the requester still work?")
        Urgency urgency,

        @Schema(
                description = "The person concerned, when not the caller: technicians and managers only",
                types = {"string", "null"})
        String requesterId) {

    OpenTicket toDomain() {
        return new OpenTicket(
                type,
                new Title(title),
                new Description(description),
                requesterId == null ? null : new UserId(requesterId),
                new CategoryId(categoryId),
                impact,
                urgency);
    }
}
