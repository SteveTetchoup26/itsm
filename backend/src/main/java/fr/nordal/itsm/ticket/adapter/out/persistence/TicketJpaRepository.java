package fr.nordal.itsm.ticket.adapter.out.persistence;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

interface TicketJpaRepository extends JpaRepository<TicketEntity, Long> {

    Optional<TicketEntity> findByReference(String reference);

    Optional<TicketEntity> findByCreatedByAndIdempotencyKey(String createdBy, String idempotencyKey);
}
