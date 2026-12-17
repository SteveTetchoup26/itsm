import { Component, inject } from '@angular/core';
import { MatButton } from '@angular/material/button';
import { OidcSecurityService } from 'angular-auth-oidc-client';

/** Public page: Keycloak does not answer, or refused the sign-in. */
@Component({
  selector: 'app-sign-in-error',
  imports: [MatButton],
  template: `
    <main class="page page--narrow">
      <h1>Connexion impossible</h1>
      <p role="alert">
        Le service de connexion ne répond pas ou a refusé la demande. Réessayez dans quelques
        instants. Si le problème continue, contactez le support informatique.
      </p>
      <button matButton="filled" type="button" (click)="signIn()">Réessayer</button>
    </main>
  `,
})
export class SignInError {
  private readonly oidc = inject(OidcSecurityService);

  protected signIn(): void {
    this.oidc.authorize();
  }
}
