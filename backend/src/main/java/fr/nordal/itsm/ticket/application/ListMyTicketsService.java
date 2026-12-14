package fr.nordal.itsm.ticket.application;

import fr.nordal.itsm.shared.CurrentUser;
import fr.nordal.itsm.ticket.domain.MyTicketsQuery;
import fr.nordal.itsm.ticket.domain.TicketSearch;
import fr.nordal.itsm.ticket.domain.TicketStatus;
import fr.nordal.itsm.ticket.domain.TicketSummaryPage;
import fr.nordal.itsm.ticket.domain.UserId;
import java.util.Set;
import org.springframework.stereotype.Service;

/**
 * US-02: the tickets of the current user, as requester or as creator (RG-12, for a collaborator).
 * The person always comes from the token, never from the request: nobody lists someone else's.
 */
@Service
public class ListMyTicketsService {

    private final TicketSearch search;

    public ListMyTicketsService(TicketSearch search) {
        this.search = search;
    }

    public TicketSummaryPage list(
            CurrentUser user, Set<TicketStatus> statuses, boolean newestFirst, int page, int size) {
        return search.find(new MyTicketsQuery(new UserId(user.id()), statuses, newestFirst, page, size));
    }
}
