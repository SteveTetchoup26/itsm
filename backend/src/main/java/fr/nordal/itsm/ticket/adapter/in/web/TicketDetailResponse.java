package fr.nordal.itsm.ticket.adapter.in.web;

import fr.nordal.itsm.ticket.application.TicketView;
import fr.nordal.itsm.ticket.domain.EventVisibility;
import fr.nordal.itsm.ticket.domain.TicketEvent;
import fr.nordal.itsm.ticket.domain.TicketEventType;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.media.Schema.RequiredMode;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/** A ticket and its public history (US-03). */
@Schema(name = "TicketDetail")
record TicketDetailResponse(
        @Schema(requiredMode = RequiredMode.REQUIRED) TicketResponse ticket,

        @Schema(requiredMode = RequiredMode.REQUIRED, description = "Public events, oldest first (§8.7)")
        List<Event> history) {

    static TicketDetailResponse of(TicketView view) {
        return new TicketDetailResponse(
                TicketResponse.of(view.ticket()),
                view.history().stream().map(Event::of).toList());
    }

    @Schema(name = "TicketEvent")
    record Event(
            @Schema(requiredMode = RequiredMode.REQUIRED) TicketEventType type,
            @Schema(requiredMode = RequiredMode.REQUIRED) EventVisibility visibility,
            @Schema(requiredMode = RequiredMode.REQUIRED) String actorId,
            @Schema(requiredMode = RequiredMode.REQUIRED) Instant occurredAt,

            @Schema(
                    requiredMode = RequiredMode.REQUIRED,
                    description = "New values, and old ones when something changed",
                    example = "{\"status\": \"NEW\", \"priority\": \"P3\"}")
            Map<String, String> details) {

        static Event of(TicketEvent event) {
            return new Event(
                    event.type(), event.visibility(), event.actor().value(), event.occurredAt(), event.details());
        }
    }
}
