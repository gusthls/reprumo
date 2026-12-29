import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { Auth } from '../auth/auth';
import { Login } from './login';

describe('Login', () => {
  let fixture: ComponentFixture<Login>;
  let http: HttpTestingController;
  let navigate: ReturnType<typeof vi.spyOn>;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [Login],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    }).compileComponents();
    fixture = TestBed.createComponent(Login);
    http = TestBed.inject(HttpTestingController);
    navigate = vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockResolvedValue(true);
    fixture.detectChanges();
  });

  afterEach(() => {
    http.verify();
    vi.restoreAllMocks();
  });

  function input(id: string): HTMLInputElement {
    return fixture.nativeElement.querySelector(`#${id}`);
  }

  function setValue(id: string, value: string): void {
    input(id).value = value;
    input(id).dispatchEvent(new Event('input'));
  }

  function fill(password = 'senha ficticia para teste'): void {
    setValue('login-email', 'alex@example.com');
    setValue('login-password', password);
  }

  function submit(): void {
    fixture.nativeElement
      .querySelector('form')
      .dispatchEvent(new Event('submit', { cancelable: true }));
    fixture.detectChanges();
  }

  function authenticate(): void {
    http.expectOne('/api/auth/login').flush({
      accessToken: 'test-access-token',
      tokenType: 'Bearer',
      expiresIn: 10800,
    });
    const me = http.expectOne('/api/auth/me');
    expect(me.request.headers.get('Authorization')).toBe('Bearer test-access-token');
    me.flush({
      id: 'user-id',
      name: 'Alex',
      email: 'alex@example.com',
      createdAt: '2026-12-29T00:00:00Z',
    });
    fixture.detectChanges();
  }

  it('focuses and describes the first invalid field without sending a request', () => {
    setValue('login-email', 'invalido');
    submit();
    expect(document.activeElement).toBe(input('login-email'));
    expect(input('login-email').getAttribute('aria-invalid')).toBe('true');
    expect(input('login-email').getAttribute('aria-describedby')).toBeTruthy();
    expect(fixture.nativeElement.textContent).toContain('Informe um e-mail válido');
    expect(fixture.nativeElement.textContent).toContain('Informe sua senha.');
    http.expectNone('/api/auth/login');
  });

  it.each([
    ['invalido', 'senha valida'],
    ['alex@localhost', 'senha valida'],
    ['alex@example.com', '   '],
    ['alex@example.com', 'x'.repeat(129)],
  ])('rejects invalid credentials locally (%s)', (email, password) => {
    setValue('login-email', email);
    setValue('login-password', password);
    submit();
    http.expectNone('/api/auth/login');
  });

  it.each([1, 128])('accepts the login password boundary of %i characters', (length) => {
    fill('x'.repeat(length));
    submit();
    authenticate();
    expect(navigate).toHaveBeenCalledWith('/inicio', { replaceUrl: true });
  });

  it('normalizes only email, prevents duplicate requests and clears credentials after success', () => {
    const storage = vi.spyOn(Storage.prototype, 'setItem');
    const password = '  minha senha de teste  ';
    fill(password);
    setValue('login-email', '  ALEX@Example.com  ');
    submit();
    submit();
    const request = http.expectOne('/api/auth/login');
    expect(request.request.method).toBe('POST');
    expect(request.request.body).toEqual({ email: 'alex@example.com', password });
    expect(input('login-password').disabled).toBe(true);
    expect(fixture.nativeElement.querySelector('button[type="submit"]').disabled).toBe(true);
    expect(fixture.nativeElement.querySelector('form').getAttribute('aria-busy')).toBe('true');
    expect(fixture.nativeElement.querySelector('mat-progress-bar')).not.toBeNull();
    request.flush({ accessToken: 'test-access-token', tokenType: 'Bearer', expiresIn: 10800 });
    expect(navigate).not.toHaveBeenCalled();
    expect(input('login-password').disabled).toBe(true);
    http.expectOne('/api/auth/me').flush({
      id: 'user-id',
      name: 'Alex',
      email: 'alex@example.com',
      createdAt: '2026-12-29T00:00:00Z',
    });
    fixture.detectChanges();

    expect(navigate).toHaveBeenCalledWith('/inicio', { replaceUrl: true });
    expect(TestBed.inject(Auth).user()?.name).toBe('Alex');
    expect(fixture.nativeElement.textContent).not.toContain(password);
    expect(fixture.nativeElement.textContent).not.toContain('test-access-token');
    expect(storage).not.toHaveBeenCalled();
    expect(input('login-password').value).toBe('');
    expect(input('login-email').value).toBe('');
  });

  it('uses the same credential error for any unauthorized login and lets the user retry', () => {
    fill();
    submit();
    http
      .expectOne('/api/auth/login')
      .flush({ detail: 'Internal account details' }, { status: 401, statusText: 'Unauthorized' });
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('[role="alert"]').textContent).toContain(
      'E-mail ou senha incorretos.',
    );
    expect(fixture.nativeElement.textContent).not.toContain('Internal account details');
    expect(input('login-password').value).toBe('');
    expect(input('login-password').type).toBe('password');
    expect(document.activeElement).toBe(input('login-password'));
    setValue('login-password', 'senha corrigida');
    submit();
    authenticate();
    expect(navigate).toHaveBeenCalledWith('/inicio', { replaceUrl: true });
  });

  it.each([
    [400, 'Confira o e-mail e a senha'],
    [429, 'Muitas tentativas'],
    [500, 'Não foi possível entrar'],
    [503, 'Não foi possível entrar'],
  ])('surfaces HTTP %i with recoverable feedback', (status, message) => {
    fill();
    submit();
    http
      .expectOne('/api/auth/login')
      .flush({ detail: 'Sensitive server details' }, { status, statusText: 'Request failed' });
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('[role="alert"]').textContent).toContain(message);
    expect(fixture.nativeElement.textContent).not.toContain('Sensitive server details');
    expect(input('login-email').disabled).toBe(false);
    expect(fixture.nativeElement.querySelector('button[type="submit"]').disabled).toBe(false);
  });

  it('keeps entered credentials available after a connection error', () => {
    fill();
    submit();
    http.expectOne('/api/auth/login').error(new ProgressEvent('error'));
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('[role="alert"]').textContent).toContain(
      'Verifique sua conexão',
    );
    expect(input('login-password').value).toBe('senha ficticia para teste');
    expect(input('login-password').disabled).toBe(false);
  });

  it.each([
    null,
    {},
    { accessToken: '', tokenType: 'Bearer', expiresIn: 10800 },
    { accessToken: 'test-access-token', tokenType: 'Other', expiresIn: 10800 },
    { accessToken: 'test-access-token', tokenType: 'Bearer', expiresIn: 0 },
  ])('does not present malformed success responses as a valid login', (response) => {
    fill();
    submit();
    http.expectOne('/api/auth/login').flush(response);
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('[role="status"]')).toBeNull();
    expect(fixture.nativeElement.querySelector('[role="alert"]').textContent).toContain(
      'Não foi possível entrar',
    );
  });

  it('toggles visibility without submitting and hides the password again when sending', () => {
    fill();
    expect(input('login-password').type).toBe('password');
    const toggle: HTMLButtonElement = fixture.nativeElement.querySelector('.password-toggle');
    toggle.click();
    fixture.detectChanges();
    expect(input('login-password').type).toBe('text');
    expect(toggle.getAttribute('aria-pressed')).toBe('true');
    http.expectNone('/api/auth/login');
    submit();
    expect(input('login-password').type).toBe('password');
    expect(toggle.disabled).toBe(true);
    authenticate();
  });

  it('cancels the request when leaving the login screen', () => {
    fill();
    submit();
    const request = http.expectOne('/api/auth/login');
    fixture.destroy();
    expect(request.cancelled).toBe(true);
  });

  it('cancels current-user verification when leaving before it completes', () => {
    fill();
    submit();
    http.expectOne('/api/auth/login').flush({
      accessToken: 'test-access-token',
      tokenType: 'Bearer',
      expiresIn: 10800,
    });
    const request = http.expectOne('/api/auth/me');
    fixture.destroy();
    expect(request.cancelled).toBe(true);
    expect(TestBed.inject(Auth).user()).toBeNull();
    expect(navigate).not.toHaveBeenCalled();
  });

  it('shows a verification failure instead of blaming valid credentials', () => {
    fill();
    submit();
    http.expectOne('/api/auth/login').flush({
      accessToken: 'test-access-token',
      tokenType: 'Bearer',
      expiresIn: 10800,
    });
    http.expectOne('/api/auth/me').flush(null, { status: 401, statusText: 'Unauthorized' });
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('[role="alert"]').textContent).toContain(
      'Não foi possível validar sua sessão',
    );
    expect(input('login-password').disabled).toBe(false);
    expect(navigate).not.toHaveBeenCalled();
  });

  it('provides a real registration link and password manager hints', () => {
    expect(fixture.nativeElement.querySelector('a[href="/cadastro"]')).not.toBeNull();
    expect(input('login-email').autocomplete).toBe('username');
    expect(input('login-password').autocomplete).toBe('current-password');
    expect(input('login-email').getAttribute('inputmode')).toBe('email');
  });

  it('moves from email to password with the keyboard next action without submitting', () => {
    setValue('login-email', 'alex@example.com');
    input('login-email').focus();
    const next = new KeyboardEvent('keydown', {
      key: 'Enter',
      bubbles: true,
      cancelable: true,
    });
    input('login-email').dispatchEvent(next);
    expect(next.defaultPrevented).toBe(true);
    expect(document.activeElement).toBe(input('login-password'));
    http.expectNone('/api/auth/login');
  });
});
