import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { authInterceptor, OidcSecurityService } from 'angular-auth-oidc-client';
import { firstValueFrom } from 'rxjs';
import { provideOidcTesting } from '../../../testing/oidc-testing';

describe('access token on HTTP requests', () => {
  async function authorizationSentTo(
    url: string,
    session: Parameters<typeof provideOidcTesting>[0] = {
      accessToken: 'abc',
      expiresInSeconds: 300,
    },
  ): Promise<string | null> {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([authInterceptor()])),
        provideHttpClientTesting(),
        provideOidcTesting(session),
      ],
    });
    // As at startup: until then the interceptor has no configuration and ignores every request.
    await firstValueFrom(TestBed.inject(OidcSecurityService).checkAuth());
    TestBed.inject(HttpClient).get(url).subscribe();
    return TestBed.inject(HttpTestingController)
      .expectOne(url)
      .request.headers.get('Authorization');
  }

  it('is added to the calls to our API', async () => {
    expect(await authorizationSentTo('/api/v1/me')).toBe('Bearer abc');
  });

  it.each(['https://example.com/api/v1/me', '/config.json', '/apiary'])(
    'is never sent to %s',
    async (url) => {
      expect(await authorizationSentTo(url)).toBeNull();
    },
  );

  it('is absent when nobody is signed in', async () => {
    expect(await authorizationSentTo('/api/v1/me', null)).toBeNull();
  });
});
