import { BreakpointObserver } from '@angular/cdk/layout';
import { DatePipe } from '@angular/common';
import { httpResource } from '@angular/common/http';
import { Component, computed, inject, input, numberAttribute } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { MatButton, MatIconButton } from '@angular/material/button';
import { MatFormField, MatLabel } from '@angular/material/form-field';
import { MatOption, MatSelect } from '@angular/material/select';
import { Router, RouterLink } from '@angular/router';
import { PriorityBadge, StatusBadge } from '../badges';
import { STATUS_LABELS, STATUSES, TicketPage, TicketStatus } from '../ticket';

export const PAGE_SIZE = 20;

type SortOrder = 'desc' | 'asc';

/**
 * US-02. The filter, the order and the page live in the address (?status=NEW&sort=asc&page=2):
 * a list can be bookmarked or shared, and the Back button returns to the same list.
 */
@Component({
  selector: 'app-ticket-list',
  imports: [
    DatePipe,
    MatButton,
    MatFormField,
    MatIconButton,
    MatLabel,
    MatOption,
    MatSelect,
    PriorityBadge,
    RouterLink,
    StatusBadge,
  ],
  templateUrl: './ticket-list.html',
  styleUrl: './ticket-list.scss',
})
export class TicketList {
  private readonly router = inject(Router);

  // Query parameters, bound by the router (withComponentInputBinding); anything unexpected is ignored.
  readonly status = input<TicketStatus | undefined, string | undefined>(undefined, {
    transform: (value) => STATUSES.find((status) => status === value),
  });
  readonly sort = input<SortOrder, string | undefined>('desc', {
    transform: (value) => (value === 'asc' ? 'asc' : 'desc'),
  });
  /** From 1 in the address, for people; from 0 in the API. */
  readonly page = input<number, string | undefined>(1, {
    transform: (value) => Math.max(1, numberAttribute(value, 1)),
  });

  protected readonly statuses = STATUSES;
  protected readonly statusLabels = STATUS_LABELS;
  protected readonly compact = toSignal(
    inject(BreakpointObserver).observe('(max-width: 599.98px)'),
  );

  protected readonly tickets = httpResource<TicketPage>(() => ({
    url: '/api/v1/tickets',
    params: {
      ...(this.status() ? { status: this.status()! } : {}),
      sort: `createdAt,${this.sort()}`,
      page: this.page() - 1,
      size: PAGE_SIZE,
    },
  }));

  protected readonly range = computed(() => {
    const page = this.tickets.value();
    if (!page || page.content.length === 0) {
      return null;
    }
    const first = page.page * page.size + 1;
    return {
      first,
      last: first + page.content.length - 1,
      total: page.totalElements,
      hasPrevious: page.page > 0,
      hasNext: first + page.content.length - 1 < page.totalElements,
    };
  });

  /** '' stands for every status: a select shows nothing for an undefined value. */
  protected filterBy(status: TicketStatus | ''): void {
    // A new filter starts again from the first page.
    this.show({ status: status || undefined, page: undefined });
  }

  protected sortBy(sort: SortOrder): void {
    this.show({ sort: sort === 'desc' ? undefined : sort, page: undefined });
  }

  protected goTo(page: number): void {
    this.show({ page: page === 1 ? undefined : page });
  }

  private show(params: Record<string, string | number | undefined>): void {
    void this.router.navigate([], { queryParams: params, queryParamsHandling: 'merge' });
  }
}
