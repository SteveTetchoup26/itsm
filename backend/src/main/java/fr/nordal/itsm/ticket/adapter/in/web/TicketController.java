package fr.nordal.itsm.ticket.adapter.in.web;

import fr.nordal.itsm.shared.CurrentUserProvider;
import fr.nordal.itsm.ticket.application.ListMyTicketsService;
import fr.nordal.itsm.ticket.application.OpenTicketService;
import fr.nordal.itsm.ticket.application.OpenedTicket;
import fr.nordal.itsm.ticket.application.ViewTicketService;
import fr.nordal.itsm.ticket.domain.IdempotencyKey;
import fr.nordal.itsm.ticket.domain.MyTicketsQuery;
import fr.nordal.itsm.ticket.domain.TicketStatus;
import io.swagger.v3.oas.annotations.Parameter;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import java.net.URI;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Inbound adapter: HTTP to the use cases of the ticket module. */
@RestController
@RequestMapping("/api/v1/tickets")
class TicketController {

    static final String IDEMPOTENCY_KEY = "Idempotency-Key";
    static final String IDEMPOTENT_REPLAYED = "Idempotent-Replayed";
    static final String SORT_NEWEST_FIRST = "createdAt,desc";

    private final OpenTicketService openTicket;
    private final ListMyTicketsService listMyTickets;
    private final ViewTicketService viewTicket;
    private final CurrentUserProvider currentUserProvider;

    TicketController(
            OpenTicketService openTicket,
            ListMyTicketsService listMyTickets,
            ViewTicketService viewTicket,
            CurrentUserProvider currentUserProvider) {
        this.openTicket = openTicket;
        this.listMyTickets = listMyTickets;
        this.viewTicket = viewTicket;
        this.currentUserProvider = currentUserProvider;
    }

    /**
     * US-02: the tickets the caller requested or created (RG-12), newest first by default. A wrong
     * parameter (unknown status, size above 100, other sort) is a 400.
     */
    @GetMapping
    TicketPageResponse myTickets(
            @Parameter(description = "Statuses to keep, comma separated (NEW,ASSIGNED); all when absent")
                    @RequestParam(name = "status", required = false)
                    Set<TicketStatus> statuses,
            @Parameter(description = "createdAt,desc (default) or createdAt,asc")
                    @RequestParam(defaultValue = SORT_NEWEST_FIRST)
                    @Pattern(regexp = "createdAt,(asc|desc)", message = "Expected createdAt,desc or createdAt,asc")
                    String sort,
            @Parameter(description = "From 0") @RequestParam(defaultValue = "0") @Min(0) int page,
            @Parameter(description = "1 to 100")
                    @RequestParam(defaultValue = "20")
                    @Min(1)
                    @Max(MyTicketsQuery.MAX_SIZE)
                    int size) {
        boolean newestFirst = SORT_NEWEST_FIRST.equals(sort);
        return TicketPageResponse.of(
                listMyTickets.list(currentUserProvider.currentUser(), statuses, newestFirst, page, size));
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

    /**
     * US-03: the ticket and its public history. 404 when it does not exist, and equally when the
     * caller is neither its requester nor its creator (RG-12): its existence is not revealed.
     */
    @GetMapping("/{reference}")
    TicketDetailResponse ticket(@Parameter(example = "INC-2026-000123") @PathVariable String reference) {
        return TicketDetailResponse.of(viewTicket.view(reference, currentUserProvider.currentUser()));
    }
}
