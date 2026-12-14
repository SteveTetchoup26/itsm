package fr.nordal.itsm.ticket.adapter.in.web;

import fr.nordal.itsm.ticket.domain.Impact;
import fr.nordal.itsm.ticket.domain.Priority;
import fr.nordal.itsm.ticket.domain.Ticket;
import fr.nordal.itsm.ticket.domain.TicketStatus;
import fr.nordal.itsm.ticket.domain.TicketType;
import fr.nordal.itsm.ticket.domain.Urgency;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.media.Schema.RequiredMode;
import java.time.Instant;

@Schema(name = "Ticket")
record TicketResponse(
        @Schema(requiredMode = RequiredMode.REQUIRED, example = "INC-2026-000123")
        String reference,

        @Schema(requiredMode = RequiredMode.REQUIRED) TicketType type,
        @Schema(requiredMode = RequiredMode.REQUIRED) String title,
        @Schema(requiredMode = RequiredMode.REQUIRED) String description,
        @Schema(requiredMode = RequiredMode.REQUIRED) TicketStatus status,

        @Schema(requiredMode = RequiredMode.REQUIRED, description = "Computed from impact and urgency (RG-01)")
        Priority priority,

        @Schema(requiredMode = RequiredMode.REQUIRED) Impact impact,
        @Schema(requiredMode = RequiredMode.REQUIRED) Urgency urgency,
        @Schema(requiredMode = RequiredMode.REQUIRED) long categoryId,
        @Schema(requiredMode = RequiredMode.REQUIRED) long assignedGroupId,
        @Schema(requiredMode = RequiredMode.REQUIRED) String requesterId,
        @Schema(requiredMode = RequiredMode.REQUIRED) String createdBy,
        @Schema(requiredMode = RequiredMode.REQUIRED) Instant createdAt) {

    static TicketResponse of(Ticket ticket) {
        return new TicketResponse(
                ticket.reference().toString(),
                ticket.type(),
                ticket.title().value(),
                ticket.description().value(),
                ticket.status(),
                ticket.priority(),
                ticket.impact(),
                ticket.urgency(),
                ticket.category().value(),
                ticket.assignedGroup().value(),
                ticket.requester().value(),
                ticket.createdBy().value(),
                ticket.createdAt());
    }
}
