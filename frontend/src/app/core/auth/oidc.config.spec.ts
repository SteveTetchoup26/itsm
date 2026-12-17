import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { OpenIdConfiguration } from 'angular-auth-oidc-client';
import { oidcConfigLoader } from './oidc.config';

describe('oidcConfigLoader', () => {
  it('takes the address of Keycloak from /config.json', () => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    let configs: OpenIdConfiguration[] = [];

    TestBed.runInInjectionContext(oidcConfigLoader)
      .loadConfigs()
      .subscribe((loaded) => (configs = loaded));
    TestBed.inject(HttpTestingController)
      .expectOne('/config.json')
      .flush({ oidcAuthority: 'https://id.example.com/realms/nordal' });

    expect(configs).toHaveLength(1);
    expect(configs[0].authority).toBe('https://id.example.com/realms/nordal');
    expect(configs[0].redirectUrl).toBe(`${window.location.origin}/`);
  });
});
