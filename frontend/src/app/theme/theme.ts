import { DOCUMENT, inject, Injectable, signal } from '@angular/core';

export type ThemePreference = 'system' | 'light' | 'dark';

export function isThemePreference(value: unknown): value is ThemePreference {
  return value === 'system' || value === 'light' || value === 'dark';
}

@Injectable({ providedIn: 'root' })
export class Theme {
  private readonly root = inject(DOCUMENT).documentElement;
  private readonly preferenceState = signal<ThemePreference>('system');
  private readonly errorState = signal('');

  readonly preference = this.preferenceState.asReadonly();
  readonly error = this.errorState.asReadonly();

  constructor() {
    const preference = this.root.getAttribute('data-theme');
    if (isThemePreference(preference)) {
      this.preferenceState.set(preference);
    }
    const storageError = this.root.getAttribute('data-theme-storage-error');
    if (storageError === 'unavailable') {
      this.errorState.set(
        'Não foi possível ler o tema salvo neste navegador. O tema do sistema foi aplicado.',
      );
    } else if (
      storageError === 'invalid' ||
      (preference !== null && !isThemePreference(preference))
    ) {
      this.root.setAttribute('data-theme', 'system');
      this.errorState.set('O tema salvo é inválido. Escolha um tema novamente.');
    }
  }

  setPreference(preference: ThemePreference): void {
    this.preferenceState.set(preference);
    this.root.setAttribute('data-theme', preference);
    try {
      localStorage.setItem('reprumo.theme', preference);
      this.root.removeAttribute('data-theme-storage-error');
      this.errorState.set('');
    } catch (error) {
      if (
        !(error instanceof DOMException) ||
        !['SecurityError', 'QuotaExceededError'].includes(error.name)
      ) {
        throw error;
      }
      this.errorState.set(
        'Tema aplicado apenas nesta aba: não foi possível salvar a escolha neste navegador.',
      );
    }
  }
}
