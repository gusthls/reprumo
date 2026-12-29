import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';

export interface CreateUserRequest {
  name: string;
  email: string;
  password: string;
}

export interface UserResponse {
  id: string;
  name: string;
  email: string;
  createdAt: string;
}

@Injectable({ providedIn: 'root' })
export class RegistrationApi {
  private readonly http = inject(HttpClient);

  create(request: CreateUserRequest) {
    return this.http.post<UserResponse>('/api/users', request);
  }
}
