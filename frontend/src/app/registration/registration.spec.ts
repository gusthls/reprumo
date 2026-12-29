import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { Registration } from './registration';

describe('Registration', () => {
  let fixture: ComponentFixture<Registration>;
  let http: HttpTestingController;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [Registration],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    }).compileComponents();
    fixture = TestBed.createComponent(Registration);
    http = TestBed.inject(HttpTestingController);
    fixture.detectChanges();
  });

  afterEach(() => http.verify());

  function input(id: string): HTMLInputElement {
    return fixture.nativeElement.querySelector(`#${id}`);
  }

  function setValue(id: string, value: string): void {
    input(id).value = value;
    input(id).dispatchEvent(new Event('input'));
  }

  function fill(password = 'uma senha de teste segura'): void {
    setValue('name', 'Alex');
    setValue('email', 'alex@example.com');
    setValue('password', password);
    setValue('confirm-password', password);
  }

  function submit(): void {
    fixture.nativeElement
      .querySelector('form')
      .dispatchEvent(new Event('submit', { cancelable: true }));
    fixture.detectChanges();
  }

  it('does not send invalid or blank fields and exposes validation feedback', () => {
    setValue('name', '   ');
    setValue('email', 'invalido');
    setValue('password', 'curta');
    setValue('confirm-password', 'diferente');
    submit();

    http.expectNone('/api/users');
    expect(fixture.nativeElement.textContent).toContain('Informe seu nome.');
    expect(fixture.nativeElement.textContent).toContain('Informe um e-mail válido');
    expect(fixture.nativeElement.textContent).toContain('As senhas precisam ser iguais.');
  });

  it.each([11, 129])('rejects a password with %i characters', (length) => {
    fill('x'.repeat(length));
    submit();
    http.expectNone('/api/users');
  });

  it('rejects whitespace-only passwords even when they meet the length requirement', () => {
    fill(' '.repeat(12));
    submit();
    http.expectNone('/api/users');
  });

  it('rejects mismatched confirmation without sending confirmation to the API', () => {
    fill();
    setValue('confirm-password', 'outra senha de teste');
    submit();
    http.expectNone('/api/users');
  });

  it.each([12, 128])('accepts a password at the %i character boundary', (length) => {
    fill('x'.repeat(length));
    submit();
    const request = http.expectOne('/api/users');
    expect(request.request.body.password).toHaveLength(length);
    request.flush({
      id: 'user-id',
      name: 'Alex',
      email: 'alex@example.com',
      createdAt: '2026-12-29T00:00:00Z',
    });
  });

  it('normalizes identity only, prevents duplicate submission and clears credentials after success', () => {
    const password = '  minha senha de teste  ';
    fill(password);
    setValue('name', '  Alex  ');
    setValue('email', '  ALEX@Example.com  ');
    submit();
    submit();
    const request = http.expectOne('/api/users');
    expect(request.request.method).toBe('POST');
    expect(request.request.body).toEqual({ name: 'Alex', email: 'alex@example.com', password });
    expect(fixture.nativeElement.querySelector('button[type="submit"]').disabled).toBe(true);
    expect(input('password').disabled).toBe(true);
    expect(fixture.nativeElement.querySelector('mat-progress-bar')).not.toBeNull();
    request.flush({
      id: 'user-id',
      name: 'Alex',
      email: 'alex@example.com',
      createdAt: '2026-12-29T00:00:00Z',
    });
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('[role="status"]').textContent).toContain(
      'Conta criada com sucesso!',
    );
    expect(fixture.nativeElement.querySelector('input[type="password"]')).toBeNull();
    expect(fixture.nativeElement.textContent).not.toContain(password);
    expect(fixture.nativeElement.querySelector('a[href="/login"]').textContent).toContain(
      'Entrar na minha conta',
    );
    http.expectNone('/api/auth/login');
  });

  it('shows duplicate email feedback and allows correcting and retrying', () => {
    fill();
    submit();
    http.expectOne('/api/users').flush(
      {
        detail: 'internal details must not appear',
        type: 'urn:reprumo:problem:email-already-registered',
      },
      { status: 409, statusText: 'Conflict' },
    );
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('[role="alert"]').textContent).toContain(
      'e-mail já está cadastrado',
    );
    expect(fixture.nativeElement.querySelector('mat-error').textContent).toContain(
      'e-mail já está cadastrado',
    );
    expect(fixture.nativeElement.textContent).not.toContain('internal details');
    expect(input('email').disabled).toBe(false);
    setValue('email', 'outro@example.com');
    submit();
    http.expectOne('/api/users').flush({
      id: 'new-id',
      name: 'Alex',
      email: 'outro@example.com',
      createdAt: '2026-12-29T00:00:00Z',
    });
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Conta criada com sucesso!');
  });

  it.each([400, 500, 503])('surfaces HTTP %i errors without leaking server details', (status) => {
    fill();
    submit();
    http
      .expectOne('/api/users')
      .flush({ detail: 'sensitive internal details' }, { status, statusText: 'Request failed' });
    fixture.detectChanges();
    const message = fixture.nativeElement.querySelector('[role="alert"]').textContent;
    expect(message).toContain(status === 400 ? 'Confira os campos' : 'Tente novamente');
    expect(fixture.nativeElement.textContent).not.toContain('sensitive internal details');
    expect(fixture.nativeElement.querySelector('button[type="submit"]').disabled).toBe(false);
  });

  it('shows a recoverable connection error', () => {
    fill();
    submit();
    http.expectOne('/api/users').error(new ProgressEvent('error'));
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('[role="alert"]').textContent).toContain(
      'Tente novamente',
    );
    expect(input('email').disabled).toBe(false);
  });

  it('keeps passwords hidden by default and lets the user toggle visibility', () => {
    expect(input('password').type).toBe('password');
    const toggle: HTMLButtonElement = fixture.nativeElement.querySelector('.password-toggle');
    toggle.click();
    fixture.detectChanges();
    expect(input('password').type).toBe('text');
    expect(input('confirm-password').type).toBe('text');
    expect(toggle.getAttribute('aria-pressed')).toBe('true');
    http.expectNone('/api/users');
  });

  it('associates the confirmation mismatch with its input through Material error state', () => {
    fill();
    setValue('confirm-password', 'outra senha de teste');
    submit();

    const confirmation = input('confirm-password');
    const describedBy = confirmation.getAttribute('aria-describedby')?.split(' ') ?? [];
    expect(confirmation.getAttribute('aria-invalid')).toBe('true');
    const descriptions = describedBy.map(
      (id) => fixture.nativeElement.querySelector(`[id="${id}"]`)?.textContent,
    );
    expect(descriptions.join(' ')).toContain('As senhas precisam ser iguais.');
    expect(document.activeElement).toBe(confirmation);

    setValue('confirm-password', 'uma senha de teste segura');
    fixture.detectChanges();
    expect(confirmation.getAttribute('aria-invalid')).toBe('false');
    http.expectNone('/api/users');
  });

  it('focuses the first invalid field when submitting an empty form', () => {
    submit();
    expect(document.activeElement).toBe(input('name'));
    http.expectNone('/api/users');
  });

  it('cancels the request when navigating away from the registration screen', () => {
    fill();
    submit();
    const request = http.expectOne('/api/users');
    fixture.destroy();
    expect(request.cancelled).toBe(true);
  });
});
