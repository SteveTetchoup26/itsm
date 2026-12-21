import { provideHttpClient } from '@angular/common/http';
import {
  HttpTestingController,
  provideHttpClientTesting,
  TestRequest,
} from '@angular/common/http/testing';
import { Component } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { CATEGORIES, ticket } from '../../../testing/tickets';
import { TicketCreate } from './ticket-create';

@Component({ template: '' })
class Blank {}

describe('TicketCreate', () => {
  let fixture: ComponentFixture<TicketCreate>;
  let http: HttpTestingController;

  beforeEach(async () => {
    TestBed.configureTestingModule({
      imports: [TicketCreate],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([{ path: 'tickets/:reference', component: Blank }]),
      ],
    });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(TicketCreate);
    TestBed.tick();
    http.expectOne('/api/v1/categories').flush(CATEGORIES);
    await fixture.whenStable();
  });

  afterEach(() => http.verify());

  const element = () => fixture.nativeElement as HTMLElement;
  const form = () => fixture.componentInstance['ticketForm'];

  function type(selector: string, value: string) {
    const field = element().querySelector<HTMLInputElement | HTMLTextAreaElement>(selector)!;
    field.value = value;
    field.dispatchEvent(new Event('input'));
  }

  function choose(label: string) {
    const answer = [...element().querySelectorAll('label')].find((candidate) =>
      candidate.textContent?.trim().startsWith(label),
    );
    answer!.querySelector('input')!.click();
  }

  async function fillIn(title = 'Écran noir au démarrage') {
    form().rootCategoryId().value.set(1);
    await fixture.whenStable();
    form().categoryId().value.set(11);
    type('input:not([type="radio"])', title);
    type('textarea', "L'écran reste noir après le logo.");
    choose('Moi seul');
    choose('Non, je suis bloqué');
    await fixture.whenStable();
  }

  async function submit(): Promise<void> {
    element().querySelector<HTMLButtonElement>('button[type="submit"]')!.click();
    await fixture.whenStable();
  }

  /** Lets the submission action finish: it goes on after the answer, outside the change detection. */
  async function settle(): Promise<void> {
    await new Promise((resolve) => setTimeout(resolve));
    await fixture.whenStable();
  }

  const posts = () =>
    http.match((request) => request.method === 'POST' && request.url === '/api/v1/tickets');

  it('sends nothing while an answer is missing, and says which one', async () => {
    await submit();

    expect(posts()).toHaveLength(0);
    const text = element().textContent;
    expect(text).toContain('Choisissez une catégorie.');
    expect(text).toContain('Indiquez un titre.');
    expect(text).toContain('Indiquez combien de personnes sont touchées.');
    expect(text).toContain('Indiquez si vous pouvez travailler.');
  });

  it('refuses a title shorter than 5 characters before calling the API', async () => {
    await fillIn('Écr');
    await submit();

    expect(posts()).toHaveLength(0);
    expect(element().textContent).toContain('Le titre doit contenir entre 5 et 120 caractères.');
  });

  it('opens the ticket, then shows it', async () => {
    await fillIn();
    await submit();

    const [request] = posts();
    expect(request.request.body).toEqual({
      type: 'INCIDENT',
      categoryId: 11,
      title: 'Écran noir au démarrage',
      description: "L'écran reste noir après le logo.",
      impact: 'LOW',
      urgency: 'HIGH',
    });
    expect(request.request.headers.get('Idempotency-Key')).toMatch(/^[0-9a-f-]{36}$/);
    request.flush(ticket({ reference: 'INC-2026-000124' }), { status: 201, statusText: 'Created' });
    await settle();

    expect(TestBed.inject(Router).url).toBe('/tickets/INC-2026-000124');
  });

  it('shows the estimated priority once both questions are answered', async () => {
    expect(element().querySelector('[role="status"]')?.textContent).toContain(
      'Répondez aux deux questions',
    );

    await fillIn();

    expect(element().querySelector('[role="status"]')?.textContent).toContain('P3 Moyenne');
  });

  it('names the team that will handle the ticket', async () => {
    await fillIn();

    expect(element().textContent).toContain("traité par l'équipe « Poste de travail »");
  });

  it('forgets the subcategory when another category is chosen', async () => {
    await fillIn();

    form().rootCategoryId().value.set(2);
    fixture.componentInstance['selectRoot']();
    await fixture.whenStable();

    expect(form().categoryId().value()).toBeNull();
  });

  it('puts the refusals of the API under the right field, in French', async () => {
    await fillIn();
    await submit();

    posts()[0].flush(
      {
        type: 'about:blank',
        title: 'Bad Request',
        status: 400,
        code: 'VALIDATION_FAILED',
        errors: [{ field: 'categoryId', code: 'Invalid', message: 'Choose an active subcategory' }],
      },
      { status: 400, statusText: 'Bad Request' },
    );
    await settle();

    expect(
      form()
        .categoryId()
        .errors()
        .map((error) => error.message),
    ).toEqual(['Choisissez une sous-catégorie encore active.']);
    expect(element().textContent).not.toContain('Choose an active subcategory');
  });

  async function failWithNetworkError(request: TestRequest) {
    request.error(new ProgressEvent('error'));
    await settle();
  }

  it('keeps the answers and the same key when the server did not answer', async () => {
    await fillIn();
    await submit();
    const first = posts()[0];
    const key = first.request.headers.get('Idempotency-Key');
    await failWithNetworkError(first);

    expect(element().querySelector('[role="alert"]')?.textContent).toContain(
      'Le serveur ne répond pas',
    );
    await submit();

    // Same intention: if the first request did create the ticket, the API returns that one.
    const second = posts()[0];
    expect(second.request.headers.get('Idempotency-Key')).toBe(key);
    await failWithNetworkError(second);
  });

  it('uses a new key once the answers have changed', async () => {
    await fillIn();
    await submit();
    const first = posts()[0];
    const key = first.request.headers.get('Idempotency-Key');
    await failWithNetworkError(first);

    type('input:not([type="radio"])', 'Écran noir dès le démarrage');
    await submit();

    const second = posts()[0];
    expect(second.request.headers.get('Idempotency-Key')).not.toBe(key);
    await failWithNetworkError(second);
  });
});
