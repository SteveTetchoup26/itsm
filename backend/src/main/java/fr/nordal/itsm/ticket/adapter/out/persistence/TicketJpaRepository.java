package fr.nordal.itsm.ticket.adapter.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

interface TicketJpaRepository extends JpaRepository<TicketEntity, Long> {}
