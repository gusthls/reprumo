import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { Auth } from './auth';

export const authGuard: CanActivateFn = () =>
  inject(Auth).accessToken() ? true : inject(Router).parseUrl('/login');

export const guestGuard: CanActivateFn = () =>
  inject(Auth).accessToken() ? inject(Router).parseUrl('/inicio') : true;
