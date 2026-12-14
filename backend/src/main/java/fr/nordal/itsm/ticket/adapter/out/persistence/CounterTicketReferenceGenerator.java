package fr.nordal.itsm.ticket.adapter.out.persistence;

import fr.nordal.itsm.ticket.domain.TicketReference;
import fr.nordal.itsm.ticket.domain.TicketReferenceGenerator;
import fr.nordal.itsm.ticket.domain.TicketType;
import java.time.Year;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Next reference from TICKET_REFERENCE_COUNTER (V3): one row per type and year. The increment
 * locks the row until the end of the caller's transaction, which also inserts the ticket: two
 * creations of the same type wait for each other, and a rollback gives the number back (RG-11).
 */
@Component
class CounterTicketReferenceGenerator implements TicketReferenceGenerator {

    private final JdbcClient jdbcClient;

    CounterTicketReferenceGenerator(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    // MANDATORY: outside a transaction, the lock would be released before the ticket is stored.
    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public TicketReference next(TicketType type, Year year) {
        if (increment(type, year) == 0) {
            startYear(type, year);
        }
        long number = jdbcClient
                .sql(
                        "SELECT LAST_NUMBER FROM TICKET_REFERENCE_COUNTER WHERE TICKET_TYPE = :type AND REFERENCE_YEAR = :year")
                .param("type", type.name())
                .param("year", year.getValue())
                .query(Long.class)
                .single();
        return new TicketReference(type, year, number);
    }

    private int increment(TicketType type, Year year) {
        return jdbcClient
                .sql("""
                        UPDATE TICKET_REFERENCE_COUNTER SET LAST_NUMBER = LAST_NUMBER + 1
                        WHERE TICKET_TYPE = :type AND REFERENCE_YEAR = :year
                        """)
                .param("type", type.name())
                .param("year", year.getValue())
                .update();
    }

    // First ticket of the year for this type. If another transaction creates the row at the same
    // time, this insert waits for it, then fails on the primary key: the row exists, increment it.
    // Oracle only undoes the failed statement, not the transaction.
    private void startYear(TicketType type, Year year) {
        try {
            jdbcClient
                    .sql(
                            "INSERT INTO TICKET_REFERENCE_COUNTER (TICKET_TYPE, REFERENCE_YEAR, LAST_NUMBER) VALUES (:type, :year, 1)")
                    .param("type", type.name())
                    .param("year", year.getValue())
                    .update();
        } catch (DuplicateKeyException createdMeanwhile) {
            increment(type, year);
        }
    }
}
