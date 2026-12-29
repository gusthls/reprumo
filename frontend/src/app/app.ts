import { Component, inject } from '@angular/core';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { isThemePreference, Theme } from './theme/theme';

@Component({
  imports: [RouterLink, RouterLinkActive, RouterOutlet],
  selector: 'app-root',
  styleUrl: './app.scss',
  templateUrl: './app.html',
})
export class App {
  protected readonly theme = inject(Theme);

  protected changeTheme(event: Event): void {
    if (!(event.target instanceof HTMLSelectElement) || !isThemePreference(event.target.value)) {
      throw new Error('Tema selecionado inválido.');
    }
    this.theme.setPreference(event.target.value);
  }
}
