import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { ApplicationConfig, provideBrowserGlobalErrorListeners } from '@angular/core';
import { provideRouter } from '@angular/router';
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
    provideRouter(routes),
    // Handles the return from Keycloak before the first page is displayed.
    provideAuth(
      { loader: { provide: StsConfigLoader, useFactory: oidcConfigLoader } },
      withAppInitializerAuthCheck(),
    ),
  ],
};
