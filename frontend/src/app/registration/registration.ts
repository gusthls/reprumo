import { HttpErrorResponse } from '@angular/common/http';
import { Component, DestroyRef, inject, signal, viewChildren } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import {
  AbstractControl,
  FormBuilder,
  ReactiveFormsModule,
  ValidationErrors,
  ValidatorFn,
  Validators,
} from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { ErrorStateMatcher } from '@angular/material/core';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInput, MatInputModule } from '@angular/material/input';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatTooltipModule } from '@angular/material/tooltip';
import { finalize } from 'rxjs';
import { RegistrationApi } from './registration-api';

const notBlank: ValidatorFn = (control: AbstractControl): ValidationErrors | null =>
  typeof control.value === 'string' && control.value.trim().length > 0 ? null : { blank: true };

const passwordsMatch: ValidatorFn = (group: AbstractControl): ValidationErrors | null =>
  group.get('password')?.value === group.get('confirmPassword')?.value
    ? null
    : { passwordMismatch: true };

@Component({
  selector: 'app-registration',
  imports: [
    ReactiveFormsModule,
    MatButtonModule,
    MatFormFieldModule,
    MatInputModule,
    MatProgressBarModule,
    MatTooltipModule,
  ],
  templateUrl: './registration.html',
  styleUrl: './registration.scss',
})
export class Registration {
  private readonly api = inject(RegistrationApi);
  private readonly destroyRef = inject(DestroyRef);
  private readonly fb = inject(FormBuilder).nonNullable;
  private readonly inputs = viewChildren(MatInput);

  protected readonly submitting = signal(false);
  protected readonly registered = signal(false);
  protected readonly error = signal('');
  protected readonly showPassword = signal(false);
  protected readonly confirmErrorState: ErrorStateMatcher = {
    isErrorState: (control, form) =>
      !!(
        (control?.touched || form?.submitted) &&
        (control?.invalid || control?.parent?.hasError('passwordMismatch'))
      ),
  };
  protected readonly form = this.fb.group(
    {
      name: ['', [Validators.required, notBlank, Validators.maxLength(100)]],
      email: [
        '',
        [
          Validators.required,
          Validators.email,
          Validators.maxLength(254),
          Validators.pattern(/^[^\s@]+@[^\s@]+\.[^\s@]+$/),
        ],
      ],
      password: [
        '',
        [Validators.required, notBlank, Validators.minLength(12), Validators.maxLength(128)],
      ],
      confirmPassword: ['', Validators.required],
    },
    { validators: passwordsMatch },
  );

  protected normalizeIdentity(): void {
    this.form.controls.name.setValue(this.form.controls.name.value.trim());
    this.form.controls.email.setValue(this.form.controls.email.value.trim().toLowerCase());
  }

  protected submit(): void {
    if (this.submitting() || this.registered()) {
      return;
    }
    this.normalizeIdentity();
    this.form.markAllAsTouched();
    if (this.form.invalid) {
      this.inputs()
        .find(
          (input) =>
            input.ngControl?.invalid ||
            (input.id === 'confirm-password' && this.form.hasError('passwordMismatch')),
        )
        ?.focus();
      return;
    }
    const { name, email, password } = this.form.getRawValue();
    this.error.set('');
    this.submitting.set(true);
    this.form.disable();
    this.api
      .create({ name, email, password })
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => {
          this.submitting.set(false);
        }),
      )
      .subscribe({
        next: () => {
          this.form.enable();
          this.form.reset();
          this.showPassword.set(false);
          this.registered.set(true);
        },
        error: (error: unknown) => {
          this.form.enable();
          if (error instanceof HttpErrorResponse && error.status === 409) {
            this.error.set(
              'Este e-mail já está cadastrado. Use outro e-mail para criar sua conta.',
            );
            this.form.controls.email.setErrors({ duplicate: true });
          } else if (error instanceof HttpErrorResponse && error.status === 400) {
            this.error.set('O cadastro não foi aceito. Confira os campos e tente novamente.');
          } else {
            this.error.set('Não foi possível concluir o cadastro. Tente novamente em instantes.');
          }
        },
      });
  }
}
