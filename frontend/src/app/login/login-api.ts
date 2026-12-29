import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { map, Observable } from 'rxjs';

export interface LoginRequest {
  email: string;
  password: string;
}

@Injectable({ providedIn: 'root' })
export class LoginApi {
  private readonly http = inject(HttpClient);

  login(request: LoginRequest): Observable<void> {
    return this.http.post<unknown>('/api/auth/login', request).pipe(
      map((response) => {
        if (
          !response ||
          typeof response !== 'object' ||
          !('accessToken' in response) ||
          typeof response.accessToken !== 'string' ||
          response.accessToken.trim().length === 0 ||
          !('tokenType' in response) ||
          response.tokenType !== 'Bearer' ||
          !('expiresIn' in response) ||
          typeof response.expiresIn !== 'number' ||
          !Number.isFinite(response.expiresIn) ||
          response.expiresIn <= 0
        ) {
          throw new Error('Resposta de autenticação inválida.');
        }
        // Session ownership and authenticated navigation are deferred to 0006.
      }),
    );
  }
}
