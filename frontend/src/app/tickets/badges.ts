import { Component, computed, input } from '@angular/core';
import { Priority, PRIORITY_LABELS, STATUS_LABELS, TicketStatus } from './ticket';

/** Always a text with the colour: the colour alone would say nothing to some people (WCAG 1.4.1). */
@Component({
  selector: 'app-priority-badge',
  template: `<span class="badge badge--{{ priority().toLowerCase() }}">{{ label() }}</span>`,
  styleUrl: './badges.scss',
})
export class PriorityBadge {
  readonly priority = input.required<Priority>();
  protected readonly label = computed(() => PRIORITY_LABELS[this.priority()]);
}

@Component({
  selector: 'app-status-badge',
  template: `<span class="badge badge--{{ status().toLowerCase() }}">{{ label() }}</span>`,
  styleUrl: './badges.scss',
})
export class StatusBadge {
  readonly status = input.required<TicketStatus>();
  protected readonly label = computed(() => STATUS_LABELS[this.status()]);
}
