package fr.nordal.itsm.ticket.domain;

import java.util.List;

/** One page of a list, and how many tickets the whole list holds (ADR-008, rule 4). */
public record TicketSummaryPage(List<TicketSummary> content, int page, int size, long totalElements) {

    public TicketSummaryPage {
        content = List.copyOf(content);
    }
}
