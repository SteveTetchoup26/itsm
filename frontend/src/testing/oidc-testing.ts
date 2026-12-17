import { EnvironmentProviders, Provider } from '@angular/core';
import { AbstractSecurityStorage, provideAuth } from 'angular-auth-oidc-client';
import { oidcConfig } from '../app/core/auth/oidc.config';

export const AUTHORITY = 'http://keycloak.test/realms/nordal';
export const DISCOVERY_URL = `${AUTHORITY}/.well-known/openid-configuration`;

class MemoryStorage implements AbstractSecurityStorage {
  private readonly values = new Map<string, string>();

  read(key: string): string | null {
    return this.values.get(key) ?? null;
  }

  write(key: string, value: string): void {
    this.values.set(key, value);
  }

  remove(key: string): void {
    this.values.delete(key);
  }

  clear(): void {
    this.values.clear();
  }
}

/**
 * The real library with the real configuration of the application: only the browser storage is
 * replaced, holding the tokens of a session that ends in expiresInSeconds (none: signed out).
 */
export function provideOidcTesting(
  session: { accessToken: string; expiresInSeconds: number } | null,
): (Provider | EnvironmentProviders)[] {
  const storage = new MemoryStorage();
  if (session) {
    const expiresAt = Date.now() + session.expiresInSeconds * 1000;
    storage.write(
      'nordal',
      JSON.stringify({
        authzData: session.accessToken,
        access_token_expires_at: expiresAt,
        authnResult: { id_token: unsignedJwt({ exp: Math.floor(expiresAt / 1000) }) },
      }),
    );
  }
  return [
    provideAuth({ config: oidcConfig(AUTHORITY, 'http://localhost:4200') }),
    { provide: AbstractSecurityStorage, useValue: storage },
  ];
}

function unsignedJwt(claims: object): string {
  return `${btoa(JSON.stringify({ alg: 'none' }))}.${btoa(JSON.stringify(claims))}.`;
}
