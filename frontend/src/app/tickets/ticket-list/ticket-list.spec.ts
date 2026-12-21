import { provideHttpClient } from '@angular/common/http';
import {
  HttpTestingController,
  provideHttpClientTesting,
  TestRequest,
} from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter, Router, withComponentInputBinding } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { summary } from '../../../testing/tickets';
import { TicketPage } from '../ticket';
import { PAGE_SIZE, TicketList } from './ticket-list';

describe('TicketList', () => {
  let harness: RouterTestingHarness;
  let http: HttpTestingController;

  beforeEach(async () => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([{ path: 'tickets', component: TicketList }], withComponentInputBinding()),
      ],
    });
    http = TestBed.inject(HttpTestingController);
    harness = await RouterTestingHarness.create();
  });

  afterEach(() => http.verify());

  async function open(url: string): Promise<TestRequest> {
    await harness.navigateByUrl(url);
    TestBed.tick();
    return http.expectOne((request) => request.url === '/api/v1/tickets');
  }

  async function answer(request: TestRequest, page: Partial<TicketPage>) {
    request.flush({ content: [], page: 0, size: PAGE_SIZE, totalElements: 0, ...page });
    await harness.fixture.whenStable();
  }

  const element = () => harness.routeNativeElement as HTMLElement;
  const rows = () => [...element().querySelectorAll('tbody tr')].map((row) => row.textContent);

  it('asks the API for the newest tickets first, 20 per page', async () => {
    const request = await open('/tickets');

    expect(request.request.params.toString()).toBe('sort=createdAt,desc&page=0&size=20');
    await answer(request, {
      content: [summary(2, { title: 'Wi-Fi coupé', priority: 'P2', status: 'ASSIGNED' })],
      totalElements: 1,
    });
    expect(rows()[0]).toContain('INC-2026-000002');
    expect(rows()[0]).toContain('Wi-Fi coupé');
    expect(rows()[0]).toContain('P2 Haute');
    expect(rows()[0]).toContain('Assigné');
    expect(element().querySelector('caption')?.textContent).toContain('1 ticket,');
  });

  it('reads the filter, the order and the page from the address', async () => {
    const request = await open('/tickets?status=RESOLVED&sort=asc&page=3');

    expect(request.request.params.toString()).toBe(
      'status=RESOLVED&sort=createdAt,asc&page=2&size=20',
    );
    await answer(request, {});
  });

  it('ignores values of the address that the API would refuse', async () => {
    const request = await open('/tickets?status=DELETED&sort=random&page=-4');

    expect(request.request.params.toString()).toBe('sort=createdAt,desc&page=0&size=20');
    await answer(request, {});
  });

  it('starts again from the first page when the filter changes', async () => {
    await answer(await open('/tickets?page=2'), {});
    const router = TestBed.inject(Router);

    harness.routeDebugElement!.componentInstance.filterBy('ON_HOLD');

    // The new request stays pending, so wait for the address rather than for stability.
    await vi.waitFor(() => expect(router.url).toBe('/tickets?status=ON_HOLD'));
    TestBed.tick();
    await answer(
      http.expectOne((request) => request.params.get('status') === 'ON_HOLD'),
      {},
    );
  });

  it('moves to the next page and says which tickets are shown', async () => {
    await answer(await open('/tickets'), {
      content: Array.from({ length: PAGE_SIZE }, (_, index) => summary(index + 1)),
      totalElements: 45,
    });
    expect(element().querySelector('.pagination')?.textContent).toContain('1 à 20 sur 45');
    const previous = element().querySelector<HTMLButtonElement>('[aria-label="Page précédente"]');
    expect(previous?.disabled).toBe(true);

    element().querySelector<HTMLButtonElement>('[aria-label="Page suivante"]')?.click();

    await vi.waitFor(() => expect(TestBed.inject(Router).url).toBe('/tickets?page=2'));
    TestBed.tick();
    const next = http.expectOne((request) => request.params.get('page') === '1');
    await answer(next, {
      content: [summary(41)],
      page: 2,
      totalElements: 41,
    });
    expect(element().querySelector('.pagination')?.textContent).toContain('41 à 41 sur 41');
    expect(
      element().querySelector<HTMLButtonElement>('[aria-label="Page suivante"]')?.disabled,
    ).toBe(true);
  });

  it('invites to create a first ticket, or explains an empty filter', async () => {
    await answer(await open('/tickets'), {});
    expect(element().textContent).toContain("Vous n'avez encore aucun ticket.");

    await answer(await open('/tickets?status=CLOSED'), {});
    expect(element().textContent).toContain('Aucun ticket avec le statut « Clôturé »');
  });

  it('offers to retry when the list cannot be loaded', async () => {
    (await open('/tickets')).flush('', { status: 503, statusText: 'Unavailable' });
    await harness.fixture.whenStable();

    expect(element().querySelector('[role="alert"]')?.textContent).toContain(
      "n'ont pas pu être chargés",
    );
    element().querySelector<HTMLButtonElement>('[role="alert"] button')?.click();
    TestBed.tick();
    await answer(
      http.expectOne((request) => request.url === '/api/v1/tickets'),
      {},
    );
  });
});
