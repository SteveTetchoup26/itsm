package fr.nordal.itsm.ticket.adapter.in.web;

import fr.nordal.itsm.ticket.domain.Priority;
import fr.nordal.itsm.ticket.domain.TicketStatus;
import fr.nordal.itsm.ticket.domain.TicketSummary;
import fr.nordal.itsm.ticket.domain.TicketSummaryPage;
import fr.nordal.itsm.ticket.domain.TicketType;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.media.Schema.RequiredMode;
import java.time.Instant;
import java.util.List;

/** A page of tickets (ADR-008, rule 4). */
@Schema(name = "TicketPage")
record TicketPageResponse(
        @Schema(requiredMode = RequiredMode.REQUIRED) List<Item> content,

        @Schema(requiredMode = RequiredMode.REQUIRED, description = "From 0")
        int page,

        @Schema(requiredMode = RequiredMode.REQUIRED) int size,

        @Schema(requiredMode = RequiredMode.REQUIRED, description = "Tickets in the whole list")
        long totalElements) {

    static TicketPageResponse of(TicketSummaryPage page) {
        return new TicketPageResponse(
                page.content().stream().map(Item::of).toList(), page.page(), page.size(), page.totalElements());
    }

    @Schema(name = "TicketSummary")
    record Item(
            @Schema(requiredMode = RequiredMode.REQUIRED, example = "INC-2026-000123")
            String reference,

            @Schema(requiredMode = RequiredMode.REQUIRED) TicketType type,
            @Schema(requiredMode = RequiredMode.REQUIRED) String title,
            @Schema(requiredMode = RequiredMode.REQUIRED) TicketStatus status,
            @Schema(requiredMode = RequiredMode.REQUIRED) Priority priority,
            @Schema(requiredMode = RequiredMode.REQUIRED) Instant createdAt) {

        static Item of(TicketSummary ticket) {
            return new Item(
                    ticket.reference().toString(),
                    ticket.type(),
                    ticket.title(),
                    ticket.status(),
                    ticket.priority(),
                    ticket.createdAt());
        }
    }
}
