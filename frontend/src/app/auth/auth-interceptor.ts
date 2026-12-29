import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { catchError, throwError } from 'rxjs';
import { Auth } from './auth';

export const authInterceptor: HttpInterceptorFn = (request, next) => {
  const auth = inject(Auth);
  const path = request.url.split('?')[0];
  const privateApi =
    path.startsWith('/api/') &&
    !['/api/auth/login', '/api/users', '/api/health'].includes(path) &&
    !path.startsWith('/api/health/');
  const token = privateApi && !request.headers.has('Authorization') ? auth.accessToken() : null;
  const authorized = token
    ? request.clone({ setHeaders: { Authorization: `Bearer ${token}` } })
    : request;

  return next(authorized).pipe(
    catchError((error: unknown) => {
      if (token && error instanceof HttpErrorResponse && error.status === 401) {
        auth.expire(token);
      }
      return throwError(() => error);
    }),
  );
};
