import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { ApplicationConfig, LOCALE_ID, provideBrowserGlobalErrorListeners } from '@angular/core';
import { provideRouter, withComponentInputBinding } from '@angular/router';
import {
  authInterceptor,
  provideAuth,
  StsConfigLoader,
  withAppInitializerAuthCheck,
} from 'angular-auth-oidc-client';
import { routes } from './app.routes';
import { oidcConfigLoader } from './core/auth/oidc.config';

export const appConfig: ApplicationConfig = {
  providers: [
    provideBrowserGlobalErrorListeners(),
    provideHttpClient(withInterceptors([authInterceptor()])),
    // Route and query parameters arrive as component inputs (TicketList, TicketDetailPage).
    provideRouter(routes, withComponentInputBinding()),
    { provide: LOCALE_ID, useValue: 'fr' },
    // Handles the return from Keycloak before the first page is displayed.
    provideAuth(
      { loader: { provide: StsConfigLoader, useFactory: oidcConfigLoader } },
      withAppInitializerAuthCheck(),
    ),
  ],
};
