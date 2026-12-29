import { HttpErrorResponse } from '@angular/common/http';
import { Component, DestroyRef, inject, signal, viewChildren } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInput, MatInputModule } from '@angular/material/input';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatTooltipModule } from '@angular/material/tooltip';
import { Router, RouterLink } from '@angular/router';
import { finalize, switchMap } from 'rxjs';
import { Auth } from '../auth/auth';
import { emailValidators, notBlank } from '../shared/auth-validators';

@Component({
  selector: 'app-login',
  imports: [
    ReactiveFormsModule,
    RouterLink,
    MatButtonModule,
    MatFormFieldModule,
    MatInputModule,
    MatProgressBarModule,
    MatTooltipModule,
  ],
  templateUrl: './login.html',
  styleUrl: '../shared/auth-form.scss',
})
export class Login {
  protected readonly auth = inject(Auth);
  private readonly router = inject(Router);
  private readonly destroyRef = inject(DestroyRef);
  private readonly fb = inject(FormBuilder).nonNullable;
  private readonly inputs = viewChildren(MatInput);

  protected readonly submitting = signal(false);
  protected readonly error = signal('');
  protected readonly showPassword = signal(false);
  protected readonly form = this.fb.group({
    email: ['', emailValidators],
    password: ['', [Validators.required, notBlank, Validators.maxLength(128)]],
  });

  protected normalizeEmail(): void {
    const email = this.form.controls.email;
    email.setValue(email.value.trim().toLowerCase());
  }

  protected submit(): void {
    if (this.submitting()) {
      return;
    }
    this.normalizeEmail();
    this.form.markAllAsTouched();
    if (this.form.invalid) {
      this.inputs()
        .find((input) => input.ngControl?.invalid)
        ?.focus();
      return;
    }
    this.error.set('');
    this.showPassword.set(false);
    this.submitting.set(true);
    this.form.disable();
    this.auth
      .login(this.form.getRawValue())
      .pipe(
        switchMap(() => {
          this.form.reset();
          return this.router.navigateByUrl('/inicio', { replaceUrl: true });
        }),
        takeUntilDestroyed(this.destroyRef),
        finalize(() => {
          this.submitting.set(false);
          this.form.enable();
        }),
      )
      .subscribe({
        next: (navigated) => {
          if (!navigated) {
            this.error.set(
              'Você entrou, mas não foi possível abrir o início. Use o link Início no cabeçalho.',
            );
          }
        },
        error: (error: unknown) => {
          this.form.enable();
          if (
            error instanceof HttpErrorResponse &&
            error.status === 401 &&
            error.url?.endsWith('/api/auth/me')
          ) {
            this.error.set('Não foi possível validar sua sessão. Tente entrar novamente.');
          } else if (error instanceof HttpErrorResponse && error.status === 401) {
            this.error.set('E-mail ou senha incorretos. Confira seus dados e tente novamente.');
            this.form.controls.password.reset();
            this.inputs()
              .find((input) => input.id === 'login-password')
              ?.focus();
          } else if (error instanceof HttpErrorResponse && error.status === 400) {
            this.error.set('Confira o e-mail e a senha e tente novamente.');
          } else if (error instanceof HttpErrorResponse && error.status === 429) {
            this.error.set('Muitas tentativas de acesso. Aguarde um pouco e tente novamente.');
          } else if (error instanceof HttpErrorResponse && error.status === 0) {
            this.error.set('Não foi possível conectar. Verifique sua conexão e tente novamente.');
          } else {
            this.error.set('Não foi possível entrar. Tente novamente em instantes.');
          }
        },
      });
  }
}
