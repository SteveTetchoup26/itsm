package fr.nordal.itsm.ticket.adapter.in.web;

import fr.nordal.itsm.shared.CurrentUserProvider;
import fr.nordal.itsm.ticket.application.OpenTicketService;
import fr.nordal.itsm.ticket.application.OpenedTicket;
import fr.nordal.itsm.ticket.domain.IdempotencyKey;
import io.swagger.v3.oas.annotations.Parameter;
import jakarta.validation.Valid;
import java.net.URI;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Inbound adapter: HTTP to the use cases of the ticket module. */
@RestController
@RequestMapping("/api/v1/tickets")
class TicketController {

    static final String IDEMPOTENCY_KEY = "Idempotency-Key";
    static final String IDEMPOTENT_REPLAYED = "Idempotent-Replayed";

    private final OpenTicketService openTicket;
    private final CurrentUserProvider currentUserProvider;

    TicketController(OpenTicketService openTicket, CurrentUserProvider currentUserProvider) {
        this.openTicket = openTicket;
        this.currentUserProvider = currentUserProvider;
    }

    /**
     * US-01. 201 with the ticket and its address (read by reference in US-03). With an
     * Idempotency-Key, a replay answers the same 201 with the first ticket and
     * {@code Idempotent-Replayed: true}; the key with another content is refused (422).
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED) // for the contract: springdoc cannot see inside ResponseEntity
    ResponseEntity<TicketResponse> open(
            @Valid @RequestBody OpenTicketRequest request,
            @Parameter(
                            description = "One per intention to create, for instance a UUID (8 to 64 letters,"
                                    + " digits or _ . : -): a replay returns the first ticket (ADR-008)")
                    @RequestHeader(name = IDEMPOTENCY_KEY, required = false)
                    String idempotencyKey) {
        IdempotencyKey key = idempotencyKey == null ? null : new IdempotencyKey(idempotencyKey);
        OpenedTicket opened = openTicket.open(request.toDomain(), currentUserProvider.currentUser(), key);
        var response = ResponseEntity.created(
                URI.create("/api/v1/tickets/" + opened.ticket().reference()));
        if (opened.replayed()) {
            response.header(IDEMPOTENT_REPLAYED, "true");
        }
        return response.body(TicketResponse.of(opened.ticket()));
    }
}
