import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { config } from 'rxjs';
import { DISCOVERY_URL, provideOidcTesting } from '../testing/oidc-testing';
import { App } from './app';
import { routes } from './app.routes';

describe('App', () => {
  afterEach(() => (config.onUnhandledError = null));

  it('explains the problem instead of a blank page when Keycloak does not answer', async () => {
    // The library does not catch this failure: in the browser it only reaches the console.
    config.onUnhandledError = vi.fn();
    TestBed.configureTestingModule({
      imports: [App],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter(routes),
        provideOidcTesting(null),
      ],
    });
    const fixture = TestBed.createComponent(App);
    const http = TestBed.inject(HttpTestingController);
    await TestBed.inject(Router).navigateByUrl('/');

    // The library itself retries twice before giving up.
    await vi.waitFor(() => {
      http.match(DISCOVERY_URL).forEach((request) => request.error(new ProgressEvent('error')));
      expect(TestBed.inject(Router).url).toBe('/sign-in-error');
    });
    await fixture.whenStable();

    expect((fixture.nativeElement as HTMLElement).textContent).toContain('Connexion impossible');
  });
});
