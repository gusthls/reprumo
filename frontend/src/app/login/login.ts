import { HttpErrorResponse } from '@angular/common/http';
import { Component, DestroyRef, inject, signal, viewChildren } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInput, MatInputModule } from '@angular/material/input';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatTooltipModule } from '@angular/material/tooltip';
import { RouterLink } from '@angular/router';
import { finalize } from 'rxjs';
import { emailValidators, notBlank } from '../shared/auth-validators';
import { LoginApi } from './login-api';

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
  private readonly api = inject(LoginApi);
  private readonly destroyRef = inject(DestroyRef);
  private readonly fb = inject(FormBuilder).nonNullable;
  private readonly inputs = viewChildren(MatInput);

  protected readonly submitting = signal(false);
  protected readonly authenticated = signal(false);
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
    if (this.submitting() || this.authenticated()) {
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
    this.api
      .login(this.form.getRawValue())
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.submitting.set(false)),
      )
      .subscribe({
        next: () => {
          this.form.enable();
          this.form.reset();
          this.authenticated.set(true);
        },
        error: (error: unknown) => {
          this.form.enable();
          if (error instanceof HttpErrorResponse && error.status === 401) {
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
