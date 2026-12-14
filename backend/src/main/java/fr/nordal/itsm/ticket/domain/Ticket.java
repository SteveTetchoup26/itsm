package fr.nordal.itsm.ticket.domain;

import java.time.Instant;
import java.time.Year;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * A request addressed to the IT support: the aggregate of the ticket module. Its state only
 * changes through its own methods, which enforce the business rules (§8.2, RG-01, RG-11).
 */
public final class Ticket {

    /** Nordal Industries works on Paris time (functional specification §8.5): years, days, hours. */
    public static final ZoneId BUSINESS_ZONE = ZoneId.of("Europe/Paris");

    private final TicketReference reference;
    private final TicketType type;
    private final Title title;
    private final Description description;
    private final UserId requester;
    private final UserId createdBy;
    private final CategoryId category;
    private final SupportGroupId assignedGroup;
    private final Impact impact;
    private final Urgency urgency;
    private final TicketStatus status;
    private final Instant createdAt;
    // Recorded since the ticket was opened or restored, not stored yet: the repository writes them
    // with the ticket, in the same transaction.
    private final List<TicketEvent> newEvents = new ArrayList<>();

    // Checked by open(): every field is present and the reference belongs to the right sequence.
    private Ticket(
            TicketReference reference,
            OpenTicket request,
            SupportGroupId assignedGroup,
            UserId requester,
            UserId createdBy,
            TicketStatus status,
            Instant createdAt) {
        this.reference = reference;
        this.type = request.type();
        this.title = request.title();
        this.description = request.description();
        this.requester = requester;
        this.createdBy = createdBy;
        this.category = request.category();
        this.assignedGroup = assignedGroup;
        this.impact = request.impact();
        this.urgency = request.urgency();
        this.status = status;
        this.createdAt = createdAt;
    }

    /**
     * Opens a ticket in the given support group: status NEW, requester defaulting to the creator, reference taken in the
     * sequence of its type for the current year in Paris (on 31 December at 23:30 UTC, it is already
     * the next year at Nordal).
     */
    public static Ticket open(
            OpenTicket request,
            SupportGroupId assignedGroup,
            UserId creator,
            Instant now,
            TicketReferenceGenerator references) {
        Objects.requireNonNull(request, "request");
        TicketType type = Objects.requireNonNull(request.type(), "type");
        Objects.requireNonNull(request.title(), "title");
        Objects.requireNonNull(request.description(), "description");
        Objects.requireNonNull(request.category(), "category");
        Objects.requireNonNull(request.impact(), "impact");
        Objects.requireNonNull(request.urgency(), "urgency");
        Objects.requireNonNull(assignedGroup, "assignedGroup");
        Objects.requireNonNull(creator, "creator");
        Objects.requireNonNull(now, "now");

        Year year = Year.from(now.atZone(BUSINESS_ZONE));
        TicketReference reference = references.next(type, year);
        if (reference.type() != type || !reference.year().equals(year)) {
            throw new IllegalStateException(
                    "Reference %s does not belong to the sequence %s-%s".formatted(reference, type.prefix(), year));
        }

        UserId requester = request.requester() != null ? request.requester() : creator;
        Ticket ticket = new Ticket(reference, request, assignedGroup, requester, creator, TicketStatus.NEW, now);
        // The history starts with the opening (US-03): no ticket exists without it.
        ticket.newEvents.add(new TicketEvent(
                TicketEventType.CREATED,
                EventVisibility.PUBLIC,
                creator,
                now,
                Map.of(
                        "status",
                        TicketStatus.NEW.name(),
                        "priority",
                        ticket.priority().name())));
        return ticket;
    }

    /**
     * Rebuilds a ticket that was stored: no rule is checked again, its history already did. For the
     * persistence adapter only.
     */
    public static Ticket restore(
            TicketReference reference,
            OpenTicket content,
            SupportGroupId assignedGroup,
            UserId createdBy,
            TicketStatus status,
            Instant createdAt) {
        return new Ticket(reference, content, assignedGroup, content.requester(), createdBy, status, createdAt);
    }

    /**
     * RG-12, for a collaborator: the requester and the creator see the ticket. The groups of
     * technicians and managers come with their user stories.
     */
    public boolean isVisibleTo(UserId person) {
        return requester.equals(person) || createdBy.equals(person);
    }

    /** Events recorded since the ticket was opened or restored, oldest first, not stored yet. */
    public List<TicketEvent> newEvents() {
        return List.copyOf(newEvents);
    }

    /** Always computed from impact and urgency, never stored apart from them (RG-01). */
    public Priority priority() {
        return Priority.of(impact, urgency);
    }

    public TicketReference reference() {
        return reference;
    }

    public TicketType type() {
        return type;
    }

    public Title title() {
        return title;
    }

    public Description description() {
        return description;
    }

    public UserId requester() {
        return requester;
    }

    public UserId createdBy() {
        return createdBy;
    }

    public CategoryId category() {
        return category;
    }

    /** Decided by the caller: the default group of the category at opening (§8.2). */
    public SupportGroupId assignedGroup() {
        return assignedGroup;
    }

    public Impact impact() {
        return impact;
    }

    public Urgency urgency() {
        return urgency;
    }

    public TicketStatus status() {
        return status;
    }

    public Instant createdAt() {
        return createdAt;
    }

    /** An entity: two tickets are the same ticket when they have the same reference (RG-11). */
    @Override
    public boolean equals(Object other) {
        return other instanceof Ticket ticket && reference.equals(ticket.reference);
    }

    @Override
    public int hashCode() {
        return reference.hashCode();
    }

    @Override
    public String toString() {
        return "Ticket " + reference;
    }
}
