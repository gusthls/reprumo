import { AbstractControl, ValidationErrors, ValidatorFn, Validators } from '@angular/forms';

export const notBlank: ValidatorFn = (control: AbstractControl): ValidationErrors | null =>
  typeof control.value === 'string' && control.value.trim().length > 0 ? null : { blank: true };

export const emailValidators: ValidatorFn[] = [
  Validators.required,
  Validators.email,
  Validators.maxLength(254),
  Validators.pattern(/^[^\s@]+@[^\s@]+\.[^\s@]+$/),
];
