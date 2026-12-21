import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { DISCOVERY_URL, provideOidcTesting } from '../testing/oidc-testing';
import { routes } from './app.routes';

describe('routes', () => {
  function configure(session: Parameters<typeof provideOidcTesting>[0]) {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter(routes),
        provideOidcTesting(session),
      ],
    });
    return TestBed.inject(HttpTestingController);
  }

  it.each(['/', '/system'])('sends a signed-out visitor of %s to Keycloak', async (url) => {
    const http = configure(null);

    const harness = await RouterTestingHarness.create(url);

    // First step of the sign-in: the library asks Keycloak for its addresses.
    http.expectOne(DISCOVERY_URL);
    expect(harness.routeNativeElement).toBeNull();
  });

  it('asks for a new sign-in when the stored tokens have expired', async () => {
    const http = configure({ accessToken: 'old-token', expiresInSeconds: -1 });

    const harness = await RouterTestingHarness.create('/');

    http.expectOne(DISCOVERY_URL);
    expect(harness.routeNativeElement).toBeNull();
  });

  it('opens the page of a signed-in user', async () => {
    const http = configure({ accessToken: 'token', expiresInSeconds: 300 });

    const harness = await RouterTestingHarness.create('/system');

    http.expectNone(DISCOVERY_URL);
    expect(harness.routeNativeElement?.querySelector('h1')?.textContent).toBe('État du système');
  });

  it('sends an unknown address to the home page', async () => {
    configure({ accessToken: 'token', expiresInSeconds: 300 });

    await RouterTestingHarness.create('/does-not-exist');

    expect(TestBed.inject(Router).url).toBe('/');
  });

  it('opens the sign-in error page without a session', async () => {
    const http = configure(null);

    const harness = await RouterTestingHarness.create('/sign-in-error');

    http.expectNone(DISCOVERY_URL);
    expect(harness.routeNativeElement?.textContent).toContain('Connexion impossible');
  });
});
