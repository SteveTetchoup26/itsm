import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { SOPHIE, summary } from '../../testing/tickets';
import { Home } from './home';

describe('Home', () => {
  it('greets the user and lists their open tickets', async () => {
    TestBed.configureTestingModule({
      imports: [Home],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    });
    const fixture = TestBed.createComponent(Home);
    const http = TestBed.inject(HttpTestingController);
    TestBed.tick();

    http.expectOne('/api/v1/me').flush(SOPHIE);
    const tickets = http.expectOne((request) => request.url === '/api/v1/tickets');
    expect(tickets.request.params.get('status')).toBe('NEW,ASSIGNED,IN_PROGRESS,ON_HOLD,RESOLVED');
    expect(tickets.request.params.get('size')).toBe('5');
    tickets.flush({
      content: [summary(7, { title: 'Imprimante' })],
      page: 0,
      size: 5,
      totalElements: 1,
    });
    await fixture.whenStable();

    const text = (fixture.nativeElement as HTMLElement).textContent;
    expect(text).toContain('Bonjour Sophie Martin');
    expect(text).toContain('Imprimante');
    http.verify();
  });
});
