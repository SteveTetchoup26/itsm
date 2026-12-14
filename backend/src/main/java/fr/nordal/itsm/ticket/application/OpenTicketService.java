package fr.nordal.itsm.ticket.application;

import fr.nordal.itsm.shared.CurrentUser;
import fr.nordal.itsm.shared.IdempotencyKeyReusedException;
import fr.nordal.itsm.shared.InvalidValueException;
import fr.nordal.itsm.shared.OperationNotAllowedException;
import fr.nordal.itsm.shared.Role;
import fr.nordal.itsm.ticket.domain.CategoryRouting;
import fr.nordal.itsm.ticket.domain.DuplicateIdempotencyKeyException;
import fr.nordal.itsm.ticket.domain.IdempotencyKey;
import fr.nordal.itsm.ticket.domain.IdempotentCreation;
import fr.nordal.itsm.ticket.domain.OpenTicket;
import fr.nordal.itsm.ticket.domain.StoredCreation;
import fr.nordal.itsm.ticket.domain.SupportGroupId;
import fr.nordal.itsm.ticket.domain.Ticket;
import fr.nordal.itsm.ticket.domain.TicketReferenceGenerator;
import fr.nordal.itsm.ticket.domain.TicketRepository;
import fr.nordal.itsm.ticket.domain.UserId;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.util.HexFormat;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;

/**
 * US-01: a person opens a ticket. Orchestrates, holds no business rule of its own: rights, routing
 * and time come in, the domain decides, the ticket goes out through its port.
 *
 * <p>Transactions are explicit ({@link TransactionOperations}) rather than {@code @Transactional}:
 * when a simultaneous request with the same idempotency key wins, the current transaction is lost,
 * and the use case must start a new one to read the winner's ticket.
 */
@Service
public class OpenTicketService {

    private final CategoryRouting routing;
    private final TicketReferenceGenerator references;
    private final TicketRepository tickets;
    private final Clock clock;
    private final TransactionOperations transactions;

    public OpenTicketService(
            CategoryRouting routing,
            TicketReferenceGenerator references,
            TicketRepository tickets,
            Clock clock,
            TransactionOperations transactions) {
        this.routing = routing;
        this.references = references;
        this.tickets = tickets;
        this.clock = clock;
        this.transactions = transactions;
    }

    /** Opens a ticket without idempotency key: every call creates one. */
    public Ticket open(OpenTicket request, CurrentUser user) {
        return open(request, user, null).ticket();
    }

    /**
     * Opens a ticket. With a key (ADR-008, rule 14), a request that repeats an earlier one of the
     * same person returns the first ticket; the same key with another content is refused.
     *
     * @param key the Idempotency-Key header, or {@code null}
     * @throws IdempotencyKeyReusedException if the key was used for a different request
     */
    public OpenedTicket open(OpenTicket request, CurrentUser user, IdempotencyKey key) {
        Objects.requireNonNull(request.category(), "category");
        UserId creator = new UserId(user.id());
        if (request.requester() != null && !request.requester().equals(creator) && !mayActForOthers(user)) {
            throw new OperationNotAllowedException(
                    "Only technicians and managers open a ticket on behalf of someone else");
        }
        if (key == null) {
            return inTransaction(() -> new OpenedTicket(create(request, creator, Optional.empty()), false));
        }
        IdempotentCreation creation = new IdempotentCreation(key, fingerprint(request, creator));
        try {
            return inTransaction(() -> tickets.findCreation(creator, key)
                    .map(stored -> replay(stored, creation))
                    .orElseGet(() -> new OpenedTicket(create(request, creator, Optional.of(creation)), false)));
        } catch (DuplicateIdempotencyKeyException _) {
            // A simultaneous request with the same key committed first; our transaction (ticket and
            // reference number) was rolled back. The first ticket is the answer to both.
            return inTransaction(() -> replay(tickets.findCreation(creator, key).orElseThrow(), creation));
        }
    }

    // One transaction: the reference counter and the ticket are written together, or not at all (a
    // failure gives the number back, RG-11).
    private Ticket create(OpenTicket request, UserId creator, Optional<IdempotentCreation> creation) {
        SupportGroupId group = routing.defaultGroupOfActiveCategory(request.category())
                .orElseThrow(() -> new InvalidValueException("categoryId", "Choose an active subcategory"));
        Ticket ticket = Ticket.open(request, group, creator, clock.instant(), references);
        creation.ifPresentOrElse(c -> tickets.add(ticket, c), () -> tickets.add(ticket));
        return ticket;
    }

    private static OpenedTicket replay(StoredCreation stored, IdempotentCreation creation) {
        if (!stored.fingerprint().equals(creation.fingerprint())) {
            throw new IdempotencyKeyReusedException();
        }
        return new OpenedTicket(stored.ticket(), true);
    }

    private OpenedTicket inTransaction(Supplier<OpenedTicket> work) {
        return transactions.execute(status -> work.get());
    }

    /**
     * SHA-256 of the request as the domain understands it (title stripped, requester defaulting to
     * the creator): two requests that mean the same have the same fingerprint, whatever their JSON
     * formatting. Each field is prefixed with its length, so that no value, whatever characters it
     * holds, can be mistaken for a field boundary.
     */
    static String fingerprint(OpenTicket request, UserId creator) {
        UserId requester = request.requester() != null ? request.requester() : creator;
        var canonical = new StringBuilder();
        for (String field : new String[] {
            request.type().name(),
            request.title().value(),
            request.description().value(),
            requester.value(),
            Long.toString(request.category().value()),
            request.impact().name(),
            request.urgency().name()
        }) {
            canonical.append(field.length()).append(':').append(field);
        }
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256")
                    .digest(canonical.toString().getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            // Every Java platform must provide SHA-256.
            throw new IllegalStateException(e);
        }
    }

    // Rights matrix §11, "Créer un ticket pour un tiers".
    private static boolean mayActForOthers(CurrentUser user) {
        return user.hasRole(Role.TECHNICIAN) || user.hasRole(Role.MANAGER);
    }
}
