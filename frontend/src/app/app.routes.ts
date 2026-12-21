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
        path: 'system',
        loadComponent: () => import('./system/system-status').then((m) => m.SystemStatus),
        title: 'Nordal ITSM – État du système',
      },
      { path: '**', redirectTo: '/' },
    ],
  },
];
