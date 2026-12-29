import { HttpClient } from '@angular/common/http';
import { Component, inject, OnInit, signal } from '@angular/core';

@Component({
  selector: 'app-api-status',
  templateUrl: './api-status.html',
  styleUrl: './api-status.scss',
})
export class ApiStatus implements OnInit {
  private readonly http = inject(HttpClient);
  protected readonly apiState = signal<'loading' | 'online' | 'offline'>('loading');

  ngOnInit(): void {
    this.http.get<{ status: string }>('/api/health').subscribe({
      next: (health) => this.apiState.set(health.status === 'UP' ? 'online' : 'offline'),
      error: () => this.apiState.set('offline'),
    });
  }
}
