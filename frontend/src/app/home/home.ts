import { DatePipe } from '@angular/common';
import { httpResource } from '@angular/common/http';
import { Component, inject } from '@angular/core';
import { MatButton } from '@angular/material/button';
import { RouterLink } from '@angular/router';
import { CurrentUserStore, displayName } from '../core/auth/current-user';
import { PriorityBadge, StatusBadge } from '../tickets/badges';
import { OPEN_STATUSES, TicketPage } from '../tickets/ticket';

/** §14: shortcuts and the open tickets of the user. */
@Component({
  selector: 'app-home',
  imports: [DatePipe, MatButton, PriorityBadge, RouterLink, StatusBadge],
  templateUrl: './home.html',
  styleUrl: './home.scss',
})
export class Home {
  protected readonly user = inject(CurrentUserStore).user;
  protected readonly displayName = displayName;

  protected readonly openTickets = httpResource<TicketPage>(() => ({
    url: '/api/v1/tickets',
    params: { status: OPEN_STATUSES.join(','), size: 5 },
  }));
}
