import { HttpClient } from '@angular/common/http';
import { inject } from '@angular/core';
import { LogLevel, OpenIdConfiguration, StsConfigHttpLoader } from 'angular-auth-oidc-client';
import { map } from 'rxjs';

/** Content of /config.json: what changes from one environment to another, read at startup. */
export interface RuntimeConfig {
  /** Address of the Keycloak realm, exactly as in the iss claim of the tokens. */
  oidcAuthority: string;
}

export const SIGN_IN_ERROR_PATH = 'sign-in-error';

/** ADR-007: public client, Authorization Code flow with PKCE (always on in the library). */
export function oidcConfig(authority: string, origin: string): OpenIdConfiguration {
  return {
    configId: 'nordal',
    authority,
    clientId: 'itsm-frontend',
    responseType: 'code',
    scope: 'openid profile email',
    redirectUrl: `${origin}/`,
    postLogoutRedirectUri: `${origin}/`,
    postLoginRoute: '/',
    forbiddenRoute: `/${SIGN_IN_ERROR_PATH}`,
    unauthorizedRoute: `/${SIGN_IN_ERROR_PATH}`,
    // Access tokens live 5 minutes: renewed in the background, 30 seconds before they expire.
    silentRenew: true,
    useRefreshToken: true,
    renewTimeBeforeTokenExpiresInSeconds: 30,
    // Keycloak ties the refresh token to the session: no offline_access, which would outlive it.
    disableRefreshTokenOfflineAccessScopeWarning: true,
    // The name and the roles come from GET /api/v1/me, not from Keycloak's userinfo.
    autoUserInfo: false,
    // The token goes only to our own API: relative URLs, never another site.
    secureRoutes: ['/api/'],
    logLevel: LogLevel.Warn,
  };
}

/** One Docker image for every environment: the address of Keycloak is not compiled into it. */
export function oidcConfigLoader(): StsConfigHttpLoader {
  const config$ = inject(HttpClient)
    .get<RuntimeConfig>('/config.json')
    .pipe(map(({ oidcAuthority }) => oidcConfig(oidcAuthority, window.location.origin)));
  return new StsConfigHttpLoader(config$);
}
