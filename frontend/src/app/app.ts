import { Component, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Router, RouterOutlet } from '@angular/router';
import { EventTypes, PublicEventsService } from 'angular-auth-oidc-client';
import { filter } from 'rxjs';
import { SIGN_IN_ERROR_PATH } from './core/auth/oidc.config';

@Component({
  imports: [RouterOutlet],
  selector: 'app-root',
  template: '<router-outlet />',
})
export class App {
  constructor() {
    const router = inject(Router);
    // Keycloak does not answer: without this, the guard would leave a blank page.
    inject(PublicEventsService)
      .registerForEvents()
      .pipe(
        filter(({ type }) => type === EventTypes.ConfigLoadingFailed),
        takeUntilDestroyed(),
      )
      .subscribe(() => void router.navigate([SIGN_IN_ERROR_PATH]));
  }
}
