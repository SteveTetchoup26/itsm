import { Routes } from '@angular/router';
import { autoLoginPartialRoutesGuard } from 'angular-auth-oidc-client';
import { SIGN_IN_ERROR_PATH } from './core/auth/oidc.config';

export const routes: Routes = [
  {
    path: SIGN_IN_ERROR_PATH,
    loadComponent: () => import('./core/auth/sign-in-error').then((m) => m.SignInError),
    title: 'Nordal ITSM – Connexion impossible',
  },
  {
    // Everything else is protected: a page added below is protected without a line to remember.
    path: '',
    canActivate: [autoLoginPartialRoutesGuard],
    loadComponent: () => import('./core/layout/shell').then((m) => m.Shell),
    children: [
      {
        path: '',
        pathMatch: 'full',
        loadComponent: () => import('./home/home').then((m) => m.Home),
        title: 'Nordal ITSM – Accueil',
      },
      {
        path: 'tickets',
        loadComponent: () => import('./tickets/ticket-list/ticket-list').then((m) => m.TicketList),
        title: 'Nordal ITSM – Mes tickets',
      },
      {
        // Before tickets/:reference, which would otherwise take "new" for a reference.
        path: 'tickets/new',
        loadComponent: () =>
          import('./tickets/ticket-create/ticket-create').then((m) => m.TicketCreate),
        title: 'Nordal ITSM – Créer un ticket',
      },
      {
        path: 'tickets/:reference',
        loadComponent: () =>
          import('./tickets/ticket-detail/ticket-detail').then((m) => m.TicketDetailPage),
        title: (route) => `Nordal ITSM – Ticket ${route.paramMap.get('reference')}`,
      },
      {
        path: 'system',
        loadComponent: () => import('./system/system-status').then((m) => m.SystemStatus),
        title: 'Nordal ITSM – État du système',
      },
      { path: '**', redirectTo: '/' },
    ],
  },
];
