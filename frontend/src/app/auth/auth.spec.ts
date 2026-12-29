import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { Auth } from './auth';
import { authInterceptor } from './auth-interceptor';

const user = {
  id: '69e1ec5c-94c9-46d6-95f5-a8124d102aef',
  name: 'Alex',
  email: 'alex@example.com',
  createdAt: '2026-12-29T00:00:00Z',
};

describe('Authenticated session', () => {
  let auth: Auth;
  let http: HttpTestingController;
  let client: HttpClient;
  let navigate: ReturnType<typeof vi.spyOn>;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([authInterceptor])),
        provideHttpClientTesting(),
        provideRouter([]),
      ],
    });
    auth = TestBed.inject(Auth);
    http = TestBed.inject(HttpTestingController);
    client = TestBed.inject(HttpClient);
    navigate = vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockResolvedValue(true);
  });

  afterEach(() => {
    http.verify();
    TestBed.resetTestingModule();
    vi.useRealTimers();
    vi.restoreAllMocks();
  });

  function signIn(token = 'test-access-token', expiresIn = 10800): void {
    auth.login({ email: user.email, password: 'test-password' }).subscribe();
    http.expectOne('/api/auth/login').flush({ accessToken: token, tokenType: 'Bearer', expiresIn });
    http.expectOne('/api/auth/me').flush(user);
  }

  it('establishes a memory-only session only after verifying the current user', () => {
    const storage = vi.spyOn(Storage.prototype, 'setItem');
    let completed = false;
    auth.login({ email: user.email, password: 'test-password' }).subscribe(() => {
      completed = true;
    });
    const login = http.expectOne('/api/auth/login');
    expect(login.request.headers.has('Authorization')).toBe(false);
    login.flush({ accessToken: 'test-access-token', tokenType: 'Bearer', expiresIn: 10800 });
    expect(auth.user()).toBeNull();
    expect(completed).toBe(false);
    const currentUser = http.expectOne('/api/auth/me');
    expect(currentUser.request.headers.get('Authorization')).toBe('Bearer test-access-token');
    currentUser.flush(user);
    expect(auth.user()).toEqual(user);
    expect(auth.accessToken()).toBe('test-access-token');
    expect(completed).toBe(true);
    expect(storage).not.toHaveBeenCalled();
  });

  it.each([401, 500])(
    'does not open a session when current-user verification returns %i',
    (status) => {
      const failed = vi.fn();
      auth.login({ email: user.email, password: 'test-password' }).subscribe({ error: failed });
      http.expectOne('/api/auth/login').flush({
        accessToken: 'test-access-token',
        tokenType: 'Bearer',
        expiresIn: 10800,
      });
      http.expectOne('/api/auth/me').flush(null, { status, statusText: 'Failed' });
      expect(failed).toHaveBeenCalledOnce();
      expect(auth.user()).toBeNull();
      expect(auth.accessToken()).toBeNull();
    },
  );

  it('rejects malformed current-user data instead of creating a partial session', () => {
    const failed = vi.fn();
    auth.login({ email: user.email, password: 'test-password' }).subscribe({ error: failed });
    http.expectOne('/api/auth/login').flush({
      accessToken: 'test-access-token',
      tokenType: 'Bearer',
      expiresIn: 10800,
    });
    http.expectOne('/api/auth/me').flush({ ...user, name: null });
    expect(failed).toHaveBeenCalledOnce();
    expect(auth.user()).toBeNull();
  });

  it('adds Bearer only to private, relative application API requests', () => {
    signIn();
    client.get('/api/workout-routines').subscribe();
    const privateRequest = http.expectOne('/api/workout-routines');
    expect(privateRequest.request.headers.get('Authorization')).toBe('Bearer test-access-token');
    privateRequest.flush([]);
    for (const url of [
      '/api/health',
      '/api/users',
      '/api/auth/login',
      '/favicon.svg',
      'https://example.com/api/users',
      '//example.com/api/users',
    ]) {
      client.get(url).subscribe();
      const request = http.expectOne(url);
      expect(request.request.headers.has('Authorization')).toBe(false);
      request.flush({});
    }
    client.get('/api/custom', { headers: { Authorization: 'Bearer explicit-token' } }).subscribe();
    const explicit = http.expectOne('/api/custom');
    expect(explicit.request.headers.get('Authorization')).toBe('Bearer explicit-token');
    explicit.flush({});
  });

  it('ends an unauthorized session but preserves it on forbidden and server errors', () => {
    signIn();
    for (const status of [403, 500]) {
      client.get('/api/workout-routines').subscribe({ error: () => undefined });
      http.expectOne('/api/workout-routines').flush(null, { status, statusText: 'Failed' });
      expect(auth.user()).toEqual(user);
      expect(navigate).not.toHaveBeenCalled();
    }
    const failed = vi.fn();
    client.get('/api/workout-routines').subscribe({ error: failed });
    http
      .expectOne('/api/workout-routines')
      .flush(null, { status: 401, statusText: 'Unauthorized' });
    expect(failed).toHaveBeenCalledOnce();
    expect(auth.user()).toBeNull();
    expect(auth.expired()).toBe(true);
    expect(navigate).toHaveBeenCalledWith('/login', { replaceUrl: true });
  });

  it('does not let a late 401 discard a newer session', () => {
    signIn('old-token');
    client.get('/api/workout-routines').subscribe({ error: () => undefined });
    const oldRequest = http.expectOne('/api/workout-routines');
    signIn('new-token');
    oldRequest.flush(null, { status: 401, statusText: 'Unauthorized' });
    expect(auth.accessToken()).toBe('new-token');
    expect(navigate).not.toHaveBeenCalled();
  });

  it('clears the session at expiry, including when a sleeping tab resumes late', () => {
    vi.useFakeTimers();
    signIn('expiring-token', 2);
    vi.advanceTimersByTime(2000);
    expect(auth.user()).toBeNull();
    expect(auth.expired()).toBe(true);
    expect(navigate).toHaveBeenCalledWith('/login', { replaceUrl: true });
    signIn('sleeping-token', 2);
    vi.setSystemTime(Date.now() + 3000);
    expect(auth.accessToken()).toBeNull();
    expect(auth.user()).toBeNull();
  });

  it('logs out locally, cancels expiry and stops attaching credentials', () => {
    vi.useFakeTimers();
    signIn('logout-token', 2);
    auth.logout();
    vi.advanceTimersByTime(3000);
    expect(auth.user()).toBeNull();
    expect(auth.expired()).toBe(false);
    expect(navigate).toHaveBeenCalledTimes(1);
    client.get('/api/workout-routines').subscribe();
    const request = http.expectOne('/api/workout-routines');
    expect(request.request.headers.has('Authorization')).toBe(false);
    request.flush([]);
    http.expectNone('/api/auth/logout');
  });
});
