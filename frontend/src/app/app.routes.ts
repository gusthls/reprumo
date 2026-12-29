import { Routes } from '@angular/router';

export const routes: Routes = [
  { path: '', pathMatch: 'full', redirectTo: 'cadastro' },
  {
    path: 'login',
    title: 'Entrar | RepRumo',
    loadComponent: () => import('./login/login').then((module) => module.Login),
  },
  {
    path: 'cadastro',
    title: 'Criar conta | RepRumo',
    loadComponent: () =>
      import('./registration/registration').then((module) => module.Registration),
  },
  {
    path: 'status',
    title: 'Status da API | RepRumo',
    loadComponent: () => import('./status/api-status').then((module) => module.ApiStatus),
  },
  { path: '**', redirectTo: 'cadastro' },
];
