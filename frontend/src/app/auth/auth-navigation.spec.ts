import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { routes } from '../app.routes';
import { Auth } from './auth';
import { authInterceptor } from './auth-interceptor';

describe('Authenticated navigation', () => {
  let http: HttpTestingController;
  let auth: Auth;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([authInterceptor])),
        provideHttpClientTesting(),
        provideRouter(routes),
      ],
    });
    http = TestBed.inject(HttpTestingController);
    auth = TestBed.inject(Auth);
  });

  afterEach(() => {
    http.verify();
    vi.restoreAllMocks();
  });

  function signIn(expiresIn = 10800): void {
    auth.login({ email: 'alex@example.com', password: 'test-password' }).subscribe();
    http.expectOne('/api/auth/login').flush({
      accessToken: 'test-access-token',
      tokenType: 'Bearer',
      expiresIn,
    });
    http.expectOne('/api/auth/me').flush({
      id: 'user-id',
      name: 'Alex',
      email: 'alex@example.com',
      createdAt: '2026-12-29T00:00:00Z',
    });
  }

  it('redirects an anonymous direct visit to the private page without displaying user data', async () => {
    const harness = await RouterTestingHarness.create('/inicio');
    expect(TestBed.inject(Router).url).toBe('/login');
    expect(harness.routeNativeElement?.textContent).toContain('Entrar na sua conta');
    expect(harness.routeNativeElement?.textContent).not.toContain('Seus treinos');
    for (const path of ['/treinos', '/treinos/r1']) {
      await harness.navigateByUrl(path);
      expect(TestBed.inject(Router).url).toBe('/login');
      http.expectNone('/api/routines');
      http.expectNone('/api/routines/r1');
    }
  });

  it('opens the verified account and redirects authenticated guests away from auth forms', async () => {
    signIn();
    const harness = await RouterTestingHarness.create('/');
    expect(TestBed.inject(Router).url).toBe('/inicio');
    expect(harness.routeNativeElement?.textContent).toContain('Olá, Alex.');
    expect(harness.routeNativeElement?.textContent).toContain('alex@example.com');
    for (const path of ['/login', '/cadastro']) {
      await harness.navigateByUrl(path);
      expect(TestBed.inject(Router).url).toBe('/inicio');
    }
  });

  it('logs out, removes the private content and blocks a later visit to it', async () => {
    signIn();
    const harness = await RouterTestingHarness.create('/inicio');
    auth.logout();
    await TestBed.inject(Router).navigateByUrl('/login');
    await harness.navigateByUrl('/inicio');
    expect(TestBed.inject(Router).url).toBe('/login');
    expect(harness.routeNativeElement?.textContent).not.toContain('alex@example.com');
  });

  it('keeps registration and diagnostics public without a session', async () => {
    const harness = await RouterTestingHarness.create('/cadastro');
    expect(harness.routeNativeElement?.textContent).toContain('Criar sua conta');
    await harness.navigateByUrl('/status');
    expect(TestBed.inject(Router).url).toBe('/status');
    http.expectOne('/api/health').flush({ status: 'UP' });
  });

  it('handles expiry discovered during navigation without admitting the expired session', async () => {
    signIn();
    const harness = await RouterTestingHarness.create('/inicio');
    vi.spyOn(Date, 'now').mockReturnValue(Date.now() + 10_801_000);
    await harness.navigateByUrl('/cadastro');
    await harness.fixture.whenStable();
    expect(TestBed.inject(Router).url).toBe('/login');
    expect(auth.user()).toBeNull();
    expect(harness.routeNativeElement?.textContent).toContain('Sua sessão expirou');
  });

  it('automatically replaces the private page with the expiry message', async () => {
    const harness = await RouterTestingHarness.create('/login');
    signIn(0.2);
    await harness.navigateByUrl('/inicio');
    await vi.waitFor(() => {
      expect(auth.user()).toBeNull();
      expect(TestBed.inject(Router).url).toBe('/login');
    });
    await harness.fixture.whenStable();
    expect(harness.routeNativeElement?.textContent).toContain('Sua sessão expirou');
    expect(harness.routeNativeElement?.textContent).not.toContain('alex@example.com');
  });
});
