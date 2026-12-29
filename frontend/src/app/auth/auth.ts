import { HttpClient } from '@angular/common/http';
import { computed, DestroyRef, inject, Injectable, signal } from '@angular/core';
import { Router } from '@angular/router';
import { map, Observable, switchMap } from 'rxjs';
import { LoginApi, LoginRequest } from '../login/login-api';
import type { UserResponse } from '../registration/registration-api';

interface Session {
  accessToken: string;
  expiresAt: number;
  user: UserResponse;
}

function isUser(value: unknown): value is UserResponse {
  return (
    !!value &&
    typeof value === 'object' &&
    'id' in value &&
    typeof value.id === 'string' &&
    value.id.trim().length > 0 &&
    'name' in value &&
    typeof value.name === 'string' &&
    value.name.trim().length > 0 &&
    'email' in value &&
    typeof value.email === 'string' &&
    value.email.trim().length > 0 &&
    'createdAt' in value &&
    typeof value.createdAt === 'string' &&
    Number.isFinite(Date.parse(value.createdAt))
  );
}

@Injectable({ providedIn: 'root' })
export class Auth {
  private readonly api = inject(LoginApi);
  private readonly http = inject(HttpClient);
  private readonly router = inject(Router);
  private readonly session = signal<Session | null>(null);
  private readonly expiredState = signal(false);
  private expiryTimer: ReturnType<typeof setTimeout> | undefined;

  readonly user = computed(() => this.session()?.user ?? null);
  readonly expired = this.expiredState.asReadonly();

  constructor() {
    inject(DestroyRef).onDestroy(() => this.clear());
  }

  login(request: LoginRequest): Observable<void> {
    this.expiredState.set(false);
    const requestedAt = Date.now();
    return this.api.login(request).pipe(
      switchMap((token) =>
        this.http
          .get<unknown>('/api/auth/me', {
            headers: { Authorization: `Bearer ${token.accessToken}` },
          })
          .pipe(
            map((user) => {
              const expiresAt = requestedAt + token.expiresIn * 1000;
              if (!isUser(user) || !Number.isSafeInteger(expiresAt) || expiresAt <= Date.now()) {
                throw new Error('Resposta de autenticação inválida.');
              }
              this.clear();
              this.session.set({ accessToken: token.accessToken, expiresAt, user });
              this.scheduleExpiry();
            }),
          ),
      ),
    );
  }

  accessToken(): string | null {
    const session = this.session();
    if (session && session.expiresAt <= Date.now()) {
      this.expire(session.accessToken);
      return null;
    }
    return session?.accessToken ?? null;
  }

  expire(accessToken: string): void {
    if (this.session()?.accessToken === accessToken) {
      this.endSession(true);
    }
  }

  logout(): void {
    this.endSession(false);
  }

  private endSession(expired: boolean): void {
    this.clear();
    this.expiredState.set(expired);
    void this.router.navigateByUrl('/login', { replaceUrl: true });
  }

  private clear(): void {
    clearTimeout(this.expiryTimer);
    this.expiryTimer = undefined;
    this.session.set(null);
  }

  private scheduleExpiry(): void {
    const session = this.session();
    if (!session) {
      return;
    }
    this.expiryTimer = setTimeout(
      () => {
        if (this.session() !== session) {
          return;
        }
        if (session.expiresAt <= Date.now()) {
          this.expire(session.accessToken);
        } else {
          this.scheduleExpiry();
        }
      },
      Math.min(Math.max(0, session.expiresAt - Date.now()), 2_147_483_647),
    );
  }
}
