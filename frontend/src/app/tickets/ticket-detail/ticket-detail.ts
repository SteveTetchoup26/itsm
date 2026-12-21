import { DatePipe } from '@angular/common';
import { HttpErrorResponse, httpResource } from '@angular/common/http';
import { Component, computed, inject, input } from '@angular/core';
import { MatButton } from '@angular/material/button';
import { RouterLink } from '@angular/router';
import { CurrentUserStore } from '../../core/auth/current-user';
import { PriorityBadge, StatusBadge } from '../badges';
import { CategoryStore, categoryPath, groupLabel } from '../categories';
import {
  IMPACT_ANSWERS,
  Priority,
  PRIORITY_LABELS,
  STATUS_LABELS,
  TicketDetail,
  TicketEvent,
  TicketStatus,
  TYPE_LABELS,
  URGENCY_ANSWERS,
} from '../ticket';

/** US-03: the ticket and its public history, oldest first. */
@Component({
  selector: 'app-ticket-detail',
  imports: [DatePipe, MatButton, PriorityBadge, RouterLink, StatusBadge],
  templateUrl: './ticket-detail.html',
  styleUrl: './ticket-detail.scss',
})
export class TicketDetailPage {
  /** Path parameter :reference, bound by the router. */
  readonly reference = input.required<string>();

  private readonly categories = inject(CategoryStore).categories;
  private readonly me = inject(CurrentUserStore).user;

  protected readonly detail = httpResource<TicketDetail>(
    () => `/api/v1/tickets/${encodeURIComponent(this.reference())}`,
  );

  /** Unknown and not visible give the same 404 (RG-12): the page cannot tell them apart either. */
  protected readonly notFound = computed(
    () => (this.detail.error() as HttpErrorResponse | undefined)?.status === 404,
  );

  protected readonly typeLabels = TYPE_LABELS;
  protected readonly impactAnswers = IMPACT_ANSWERS;
  protected readonly urgencyAnswers = URGENCY_ANSWERS;

  protected category(id: number): string {
    return categoryPath(this.categories.value(), id) ?? 'Catégorie désactivée';
  }

  protected group(id: number): string {
    return groupLabel(this.categories.value(), id) ?? 'Groupe de support';
  }

  /** The API gives identifiers only: names of other people come with the people directory (I2). */
  protected person(id: string): string {
    return this.me.value()?.id === id ? 'Vous' : 'Une autre personne';
  }

  protected eventTitle(event: TicketEvent): string {
    return event.type === 'CREATED' ? 'Ticket créé' : event.type;
  }

  protected eventDetails(event: TicketEvent): string {
    const { status, priority } = event.details;
    const parts = [];
    if (status in STATUS_LABELS) {
      parts.push(`Statut ${STATUS_LABELS[status as TicketStatus]}`);
    }
    if (priority in PRIORITY_LABELS) {
      parts.push(`priorité ${PRIORITY_LABELS[priority as Priority]}`);
    }
    return parts.join(', ');
  }
}
