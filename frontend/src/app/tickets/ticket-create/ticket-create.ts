import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Component, computed, inject, signal } from '@angular/core';
import {
  disabled,
  form,
  FormField,
  FormRoot,
  maxLength,
  minLength,
  required,
  ValidationError,
  type FieldTree,
} from '@angular/forms/signals';
import { MatButton } from '@angular/material/button';
import { MatError, MatFormField, MatHint, MatLabel } from '@angular/material/form-field';
import { MatInput } from '@angular/material/input';
import { MatOption, MatSelect } from '@angular/material/select';
import { MatSnackBar } from '@angular/material/snack-bar';
import { Router, RouterLink } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { problemOf } from '../../core/http/problem';
import { PriorityBadge } from '../badges';
import { CategoryStore } from '../categories';
import {
  estimatePriority,
  IMPACT_ANSWERS,
  Level,
  OpenTicketRequest,
  Ticket,
  TicketType,
  URGENCY_ANSWERS,
} from '../ticket';

interface TicketDraft {
  type: TicketType;
  rootCategoryId: number | null;
  categoryId: number | null;
  title: string;
  description: string;
  /** Empty until answered: a radio button carries a text value. */
  impact: Level | '';
  urgency: Level | '';
}

export const TITLE_MIN = 5;
export const TITLE_MAX = 120;
export const DESCRIPTION_MAX = 5000;

/** French messages for the fields the API may refuse; it explains in English, for developers. */
const SERVER_MESSAGES: Record<string, string> = {
  title: `Le titre doit contenir entre ${TITLE_MIN} et ${TITLE_MAX} caractères.`,
  description: 'La description est obligatoire, 5 000 caractères au plus.',
  categoryId: 'Choisissez une sous-catégorie encore active.',
  impact: 'Indiquez combien de personnes sont touchées.',
  urgency: 'Indiquez si vous pouvez travailler.',
  type: 'Indiquez ce que concerne votre ticket.',
};

/** US-01: one page, every answer required, the priority is computed by the backend (RG-01). */
@Component({
  selector: 'app-ticket-create',
  imports: [
    FormField,
    FormRoot,
    MatButton,
    MatError,
    MatFormField,
    MatHint,
    MatInput,
    MatLabel,
    MatOption,
    MatSelect,
    PriorityBadge,
    RouterLink,
  ],
  templateUrl: './ticket-create.html',
  styleUrl: './ticket-create.scss',
})
export class TicketCreate {
  private readonly http = inject(HttpClient);
  private readonly router = inject(Router);
  private readonly snackBar = inject(MatSnackBar);

  protected readonly categories = inject(CategoryStore).categories;
  protected readonly impactAnswers = Object.entries(IMPACT_ANSWERS).reverse() as [Level, string][];
  protected readonly urgencyAnswers = Object.entries(URGENCY_ANSWERS) as [Level, string][];
  protected readonly descriptionMax = DESCRIPTION_MAX;

  private readonly draft = signal<TicketDraft>({
    type: 'INCIDENT',
    rootCategoryId: null,
    categoryId: null,
    title: '',
    description: '',
    impact: '',
    urgency: '',
  });

  protected readonly ticketForm = form(
    this.draft,
    (path) => {
      required(path.rootCategoryId, { message: 'Choisissez une catégorie.' });
      disabled(path.categoryId, ({ valueOf }) => valueOf(path.rootCategoryId) === null);
      required(path.categoryId, { message: 'Précisez la catégorie.' });
      required(path.title, { message: 'Indiquez un titre.' });
      minLength(path.title, TITLE_MIN, { message: SERVER_MESSAGES['title'] });
      maxLength(path.title, TITLE_MAX, { message: SERVER_MESSAGES['title'] });
      required(path.description, { message: 'Décrivez votre problème ou votre besoin.' });
      maxLength(path.description, DESCRIPTION_MAX, { message: SERVER_MESSAGES['description'] });
      required(path.impact, { message: SERVER_MESSAGES['impact'] });
      required(path.urgency, { message: SERVER_MESSAGES['urgency'] });
    },
    {
      submission: {
        action: (field) => this.open(field),
        // Takes the user to the first answer to fix, as a screen reader user would expect.
        onInvalid: (field) => field().errorSummary()[0]?.fieldTree().focusBoundControl(),
      },
    },
  );

  protected readonly subcategories = computed(() => {
    const rootId = this.draft().rootCategoryId;
    return this.categories.value().find((root) => root.id === rootId)?.subcategories ?? [];
  });

  protected readonly assignedGroup = computed(
    () =>
      this.subcategories().find((sub) => sub.id === this.draft().categoryId)?.defaultGroup.label,
  );

  protected readonly estimatedPriority = computed(() => {
    const { impact, urgency } = this.draft();
    return impact && urgency ? estimatePriority(impact, urgency) : null;
  });

  /**
   * Failure of the last sending (server unreachable...). Not a form error: that one would keep the
   * form invalid until a field changes, and the user could not simply send the same answers again.
   */
  protected readonly sendingFailure = signal<string | null>(null);

  /** One key per intention: kept while the same content is sent again, new when it changes. */
  private lastAttempt: { body: string; key: string } | null = null;

  protected selectRoot(): void {
    this.ticketForm.categoryId().value.set(null);
  }

  private async open(
    field: FieldTree<TicketDraft>,
  ): Promise<ValidationError.WithOptionalFieldTree[] | undefined> {
    const { type, categoryId, title, description, impact, urgency } = field().value();
    const request: OpenTicketRequest = {
      type,
      categoryId: categoryId!,
      title: title.trim(),
      description: description.trim(),
      impact: impact as Level,
      urgency: urgency as Level,
    };
    this.sendingFailure.set(null);
    const body = JSON.stringify(request);
    if (this.lastAttempt?.body !== body) {
      this.lastAttempt = { body, key: crypto.randomUUID() };
    }
    try {
      const ticket = await firstValueFrom(
        this.http.post<Ticket>('/api/v1/tickets', request, {
          headers: { 'Idempotency-Key': this.lastAttempt.key },
        }),
      );
      this.snackBar.open(`Ticket ${ticket.reference} créé.`, undefined, { duration: 6000 });
      await this.router.navigate(['/tickets', ticket.reference]);
      return undefined;
    } catch (error) {
      const problem = problemOf(error);
      if (problem?.code === 'VALIDATION_FAILED' && problem.errors?.length) {
        // Cleared by Signal Forms as soon as the user changes the field.
        return problem.errors.map(({ field: name }) => ({
          kind: 'server',
          message: SERVER_MESSAGES[name] ?? "Une réponse n'a pas été acceptée.",
          fieldTree: name in SERVER_MESSAGES ? field[name as keyof TicketDraft] : field,
        }));
      }
      const offline = error instanceof HttpErrorResponse && error.status === 0;
      this.sendingFailure.set(
        offline
          ? 'Le serveur ne répond pas. Vos réponses sont conservées : réessayez dans un instant.'
          : "Le ticket n'a pas pu être créé. Vos réponses sont conservées : réessayez.",
      );
      return undefined;
    }
  }
}
