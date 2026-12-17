import { BreakpointObserver } from '@angular/cdk/layout';
import { Component, computed, inject } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { MatButton, MatIconButton } from '@angular/material/button';
import { MatListItem, MatListItemIcon, MatNavList } from '@angular/material/list';
import { MatSidenav, MatSidenavContainer, MatSidenavContent } from '@angular/material/sidenav';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { OidcSecurityService } from 'angular-auth-oidc-client';
import { CurrentUserStore, displayName, roleLabels } from '../auth/current-user';

/** Frame of every protected page: header, navigation, content. */
@Component({
  selector: 'app-shell',
  imports: [
    MatButton,
    MatIconButton,
    MatListItem,
    MatListItemIcon,
    MatNavList,
    MatSidenav,
    MatSidenavContainer,
    MatSidenavContent,
    RouterLink,
    RouterLinkActive,
    RouterOutlet,
  ],
  templateUrl: './shell.html',
  styleUrl: './shell.scss',
})
export class Shell {
  private readonly oidc = inject(OidcSecurityService);
  private readonly breakpoint = toSignal(
    inject(BreakpointObserver).observe('(max-width: 959.98px)'),
  );

  protected readonly user = inject(CurrentUserStore).user;
  protected readonly displayName = displayName;
  protected readonly roleLabels = roleLabels;

  protected readonly compact = computed(() => this.breakpoint()?.matches ?? false);
  // The guard let the user in: no longer authenticated here means that the renewal failed.
  protected readonly sessionExpired = computed(() => !this.oidc.authenticated().isAuthenticated);

  protected signIn(): void {
    this.oidc.authorize();
  }

  protected signOut(): void {
    // Ends the Keycloak session too, not only the tokens of this tab.
    this.oidc.logoff().subscribe();
  }
}
