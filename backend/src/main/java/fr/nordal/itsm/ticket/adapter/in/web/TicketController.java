package fr.nordal.itsm.ticket.adapter.in.web;

import fr.nordal.itsm.shared.CurrentUserProvider;
import fr.nordal.itsm.ticket.application.OpenTicketService;
import fr.nordal.itsm.ticket.domain.Ticket;
import jakarta.validation.Valid;
import java.net.URI;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Inbound adapter: HTTP to the use cases of the ticket module. */
@RestController
@RequestMapping("/api/v1/tickets")
class TicketController {

    private final OpenTicketService openTicket;
    private final CurrentUserProvider currentUserProvider;

    TicketController(OpenTicketService openTicket, CurrentUserProvider currentUserProvider) {
        this.openTicket = openTicket;
        this.currentUserProvider = currentUserProvider;
    }

    /** US-01. 201 with the ticket and its address (read by reference in US-03). */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED) // for the contract: springdoc cannot see inside ResponseEntity
    ResponseEntity<TicketResponse> open(@Valid @RequestBody OpenTicketRequest request) {
        Ticket ticket = openTicket.open(request.toDomain(), currentUserProvider.currentUser());
        return ResponseEntity.created(URI.create("/api/v1/tickets/" + ticket.reference()))
                .body(TicketResponse.of(ticket));
    }
}
