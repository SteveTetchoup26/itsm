import { Component, inject } from '@angular/core';
import { CurrentUserStore, displayName, roleLabels } from '../core/auth/current-user';

@Component({
  selector: 'app-home',
  template: `
    <div class="page">
      @if (user.hasValue()) {
        @let current = user.value();
        <h1>Bonjour {{ displayName(current) }}</h1>
        <p>Votre profil : {{ roleLabels(current) }}.</p>
      } @else {
        <h1>Bonjour</h1>
      }
    </div>
  `,
})
export class Home {
  protected readonly user = inject(CurrentUserStore).user;
  protected readonly displayName = displayName;
  protected readonly roleLabels = roleLabels;
}
