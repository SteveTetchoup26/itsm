package fr.nordal.itsm.ticket.adapter.out.persistence;

import fr.nordal.itsm.ticket.domain.CategoryId;
import fr.nordal.itsm.ticket.domain.Description;
import fr.nordal.itsm.ticket.domain.IdempotentCreation;
import fr.nordal.itsm.ticket.domain.Impact;
import fr.nordal.itsm.ticket.domain.OpenTicket;
import fr.nordal.itsm.ticket.domain.Priority;
import fr.nordal.itsm.ticket.domain.SupportGroupId;
import fr.nordal.itsm.ticket.domain.Ticket;
import fr.nordal.itsm.ticket.domain.TicketReference;
import fr.nordal.itsm.ticket.domain.TicketStatus;
import fr.nordal.itsm.ticket.domain.TicketType;
import fr.nordal.itsm.ticket.domain.Title;
import fr.nordal.itsm.ticket.domain.Urgency;
import fr.nordal.itsm.ticket.domain.UserId;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;

/**
 * A row of TICKET (V3). Separate from the domain {@link Ticket}: the domain stays plain Java, and
 * the table can change without touching the business rules. Written by Flyway, only checked by
 * Hibernate (ddl-auto = validate).
 */
@Entity
@Table(name = "TICKET")
class TicketEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "REFERENCE", nullable = false, length = 15)
    private String reference;

    @Enumerated(EnumType.STRING)
    @Column(name = "TICKET_TYPE", nullable = false, length = 20)
    private TicketType type;

    @Column(name = "TITLE", nullable = false, length = 120)
    private String title;

    @Lob
    @Column(name = "DESCRIPTION", nullable = false)
    private String description;

    @Column(name = "REQUESTER_ID", nullable = false, length = 64)
    private String requesterId;

    @Column(name = "CREATED_BY", nullable = false, length = 64)
    private String createdBy;

    @Column(name = "CATEGORY_ID", nullable = false)
    private Long categoryId;

    @Column(name = "ASSIGNED_GROUP_ID", nullable = false)
    private Long assignedGroupId;

    @Enumerated(EnumType.STRING)
    @Column(name = "IMPACT", nullable = false, length = 10)
    private Impact impact;

    @Enumerated(EnumType.STRING)
    @Column(name = "URGENCY", nullable = false, length = 10)
    private Urgency urgency;

    // Virtual column computed by Oracle (RG-01): read, never written.
    @Enumerated(EnumType.STRING)
    @Column(name = "PRIORITY", length = 2, insertable = false, updatable = false)
    private Priority priority;

    @Enumerated(EnumType.STRING)
    @Column(name = "STATUS", nullable = false, length = 20)
    private TicketStatus status;

    @Column(name = "CREATED_AT", nullable = false)
    private Instant createdAt;

    // Idempotency-Key (V4): both or neither.
    @Column(name = "IDEMPOTENCY_KEY", length = 64)
    private String idempotencyKey;

    @Column(name = "REQUEST_FINGERPRINT", length = 64)
    private String requestFingerprint;

    // Optimistic locking (RG-15): Hibernate adds "AND VERSION = ?" to every update.
    @Version
    @Column(name = "VERSION", nullable = false)
    private Integer version;

    /** For JPA only. */
    protected TicketEntity() {}

    static TicketEntity of(Ticket ticket) {
        var entity = new TicketEntity();
        entity.reference = ticket.reference().toString();
        entity.type = ticket.type();
        entity.title = ticket.title().value();
        entity.description = ticket.description().value();
        entity.requesterId = ticket.requester().value();
        entity.createdBy = ticket.createdBy().value();
        entity.categoryId = ticket.category().value();
        entity.assignedGroupId = ticket.assignedGroup().value();
        entity.impact = ticket.impact();
        entity.urgency = ticket.urgency();
        entity.status = ticket.status();
        entity.createdAt = ticket.createdAt();
        return entity;
    }

    static TicketEntity of(Ticket ticket, IdempotentCreation creation) {
        var entity = of(ticket);
        entity.idempotencyKey = creation.key().value();
        entity.requestFingerprint = creation.fingerprint();
        return entity;
    }

    Ticket toDomain() {
        var content = new OpenTicket(
                type,
                new Title(title),
                new Description(description),
                new UserId(requesterId),
                new CategoryId(categoryId),
                impact,
                urgency);
        return Ticket.restore(
                TicketReference.parse(reference),
                content,
                new SupportGroupId(assignedGroupId),
                new UserId(createdBy),
                status,
                createdAt);
    }

    Long id() {
        return id;
    }

    String requestFingerprint() {
        return requestFingerprint;
    }
}
