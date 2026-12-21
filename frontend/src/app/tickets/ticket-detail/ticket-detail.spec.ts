import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter, withComponentInputBinding } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { CATEGORIES, detail, SOPHIE } from '../../../testing/tickets';
import { TicketDetailPage } from './ticket-detail';

describe('TicketDetailPage', () => {
  let harness: RouterTestingHarness;
  let http: HttpTestingController;

  beforeEach(async () => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter(
          [{ path: 'tickets/:reference', component: TicketDetailPage }],
          withComponentInputBinding(),
        ),
      ],
    });
    http = TestBed.inject(HttpTestingController);
    harness = await RouterTestingHarness.create();
  });

  afterEach(() => http.verify());

  async function open(reference: string) {
    await harness.navigateByUrl(`/tickets/${reference}`);
    TestBed.tick();
    http.expectOne('/api/v1/me').flush(SOPHIE);
    http.expectOne('/api/v1/categories').flush(CATEGORIES);
    return http.expectOne(`/api/v1/tickets/${reference}`);
  }

  const text = () => (harness.routeNativeElement as HTMLElement).textContent ?? '';

  it('shows the ticket with words a requester understands', async () => {
    (await open('INC-2026-000123')).flush(detail());
    await harness.fixture.whenStable();

    expect(harness.routeNativeElement?.querySelector('h1')?.textContent).toBe(
      'Écran noir au démarrage',
    );
    expect(text()).toContain('En cours');
    expect(text()).toContain('P3 Moyenne');
    expect(text()).toContain('Matériel › Poste de travail');
    expect(text()).toContain('Moi seul');
    expect(text()).toContain('Non, je suis bloqué');
  });

  it('says "Vous" for the signed-in user and stays discreet about the others', async () => {
    (await open('INC-2026-000123')).flush(detail());
    await harness.fixture.whenStable();

    const values = [...harness.routeNativeElement!.querySelectorAll('dt')].map((term) => [
      term.textContent?.trim(),
      term.nextElementSibling?.textContent?.trim(),
    ]);
    expect(values).toContainEqual(['Demandeur', 'Vous']);
    expect(values).toContainEqual(['Créé par', 'Une autre personne']);
  });

  it('lists the public history, oldest first', async () => {
    (await open('INC-2026-000123')).flush(detail());
    await harness.fixture.whenStable();

    const events = harness.routeNativeElement!.querySelectorAll('.timeline li');
    expect(events).toHaveLength(1);
    expect(events[0].textContent).toContain('Ticket créé');
    expect(events[0].textContent).toContain('Statut Nouveau, priorité P3 Moyenne');
  });

  it('gives the same answer for an unknown ticket and for the ticket of someone else', async () => {
    (await open('INC-2026-999999')).flush(
      { code: 'NOT_FOUND', status: 404, title: 'Not Found', type: 'about:blank' },
      { status: 404, statusText: 'Not Found' },
    );
    await harness.fixture.whenStable();

    expect(harness.routeNativeElement?.querySelector('h1')?.textContent).toBe('Ticket introuvable');
    expect(text()).toContain("n'existe pas, ou vous n'y avez pas accès");
  });

  it('escapes the reference before putting it in the address of the API', async () => {
    (await open('INC%2F..%2Fme')).flush(detail());
    await harness.fixture.whenStable();
  });
});
