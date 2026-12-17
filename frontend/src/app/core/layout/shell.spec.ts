import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { OidcSecurityService } from 'angular-auth-oidc-client';
import { of } from 'rxjs';
import { Shell } from './shell';

describe('Shell', () => {
  const authenticated = signal({ isAuthenticated: true, allConfigsAuthenticated: [] });
  const oidc = { authenticated, authorize: vi.fn(), logoff: vi.fn(() => of(null)) };
  let fixture: ComponentFixture<Shell>;

  beforeEach(() => {
    vi.clearAllMocks();
    authenticated.set({ isAuthenticated: true, allConfigsAuthenticated: [] });
    TestBed.configureTestingModule({
      imports: [Shell],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([]),
        { provide: OidcSecurityService, useValue: oidc },
      ],
    });
    fixture = TestBed.createComponent(Shell);
    TestBed.tick();
  });

  const element = () => fixture.nativeElement as HTMLElement;
  const me = () => TestBed.inject(HttpTestingController).expectOne('/api/v1/me');

  function click(label: string) {
    const button = [...element().querySelectorAll('button')].find(
      (candidate) => candidate.textContent?.trim() === label,
    );
    expect(button, `button "${label}"`).toBeDefined();
    button?.click();
  }

  it('shows the name and the roles of the user', async () => {
    me().flush({
      id: '1',
      username: 'karim',
      name: 'Karim Benali',
      email: null,
      roles: ['USER', 'TECHNICIAN'],
    });
    await fixture.whenStable();

    const identity = element().querySelector('.identity')?.textContent;
    expect(identity).toContain('Karim Benali');
    expect(identity).toContain('Technicien');
    expect(element().querySelector('[role="alert"]')).toBeNull();
  });

  it('signs out of Keycloak', () => {
    click('Se déconnecter');

    expect(oidc.logoff).toHaveBeenCalledOnce();
  });

  it('offers to sign in again when the session has expired', async () => {
    authenticated.set({ isAuthenticated: false, allConfigsAuthenticated: [] });
    fixture.detectChanges();

    expect(element().querySelector('[role="alert"]')?.textContent).toContain('session a expiré');
    click('Se reconnecter');
    expect(oidc.authorize).toHaveBeenCalledOnce();
  });

  it('reports that the user could not be loaded, and retries', async () => {
    me().flush('', { status: 502, statusText: 'Bad Gateway' });
    await fixture.whenStable();

    expect(element().querySelector('[role="alert"]')?.textContent).toContain(
      "n'ont pas pu être chargées",
    );
    click('Réessayer');
    TestBed.tick();
    me();
  });
});
