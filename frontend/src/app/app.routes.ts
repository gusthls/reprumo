import { Routes } from '@angular/router';
import { authGuard, guestGuard } from './auth/auth-guards';

export const routes: Routes = [
  { path: '', pathMatch: 'full', redirectTo: 'inicio' },
  {
    path: 'inicio',
    title: 'Início | RepRumo',
    canActivate: [authGuard],
    loadComponent: () => import('./home/home').then((module) => module.Home),
  },
  {
    path: 'login',
    canActivate: [guestGuard],
    title: 'Entrar | RepRumo',
    loadComponent: () => import('./login/login').then((module) => module.Login),
  },
  {
    path: 'cadastro',
    canActivate: [guestGuard],
    title: 'Criar conta | RepRumo',
    loadComponent: () =>
      import('./registration/registration').then((module) => module.Registration),
  },
  {
    path: 'status',
    title: 'Status da API | RepRumo',
    loadComponent: () => import('./status/api-status').then((module) => module.ApiStatus),
  },
  { path: '**', redirectTo: 'inicio' },
];
