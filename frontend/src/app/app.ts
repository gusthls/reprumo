import { HttpClient } from '@angular/common/http';
import { Component, inject, OnInit, signal } from '@angular/core';
import { RouterOutlet } from '@angular/router';

@Component({
  imports: [RouterOutlet],
  selector: 'app-root',
  styleUrl: './app.scss',
  templateUrl: './app.html',
})
export class App implements OnInit {
  private readonly http = inject(HttpClient);
  protected readonly apiState = signal<'loading' | 'online' | 'offline'>('loading');

  ngOnInit(): void {
    this.http.get<{ status: string }>('/api/health').subscribe({
      next: (health) => this.apiState.set(health.status === 'UP' ? 'online' : 'offline'),
      error: () => this.apiState.set('offline'),
    });
  }
}
