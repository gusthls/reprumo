import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { Profiles } from './profiles';

describe('Workout profiles', () => {
  let fixture: ComponentFixture<Profiles>;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [Profiles],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    });
    fixture = TestBed.createComponent(Profiles);
    http = TestBed.inject(HttpTestingController);
    fixture.detectChanges();
  });

  afterEach(() => http.verify());

  function button(text: string): HTMLButtonElement {
    const buttons: HTMLButtonElement[] = Array.from(
      fixture.nativeElement.querySelectorAll('button'),
    );
    const found = buttons.find((item) => item.textContent?.trim() === text);
    if (!found) throw new Error(`Missing button: ${text}`);
    return found;
  }

  function begin(name = ''): void {
    button('Novo perfil').click();
    fixture.detectChanges();
    const input: HTMLInputElement = fixture.nativeElement.querySelector('#profile-name');
    input.value = name;
    input.dispatchEvent(new Event('input'));
  }

  function submit(): void {
    fixture.nativeElement
      .querySelector('form')
      .dispatchEvent(new Event('submit', { cancelable: true }));
    fixture.detectChanges();
  }

  it('creates a default-named profile with an empty request and prevents duplicate submission', () => {
    http.expectOne('/api/routines').flush([]);
    fixture.detectChanges();
    begin();
    submit();
    submit();
    const request = http.expectOne('/api/routines');
    expect(request.request.method).toBe('POST');
    expect(request.request.body).toEqual({});
    expect(button('Criando...').disabled).toBe(true);
    request.flush({ id: 'r1', name: 'Perfil 1', exercises: [] });
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('a[href="/treinos/r1"]').textContent).toContain(
      'Perfil 1',
    );
    expect(fixture.nativeElement.querySelector('[role="status"]').textContent).toContain(
      'Perfil 1 criado',
    );
  });

  it('trims a custom name and rejects names longer than the backend limit', () => {
    http.expectOne('/api/routines').flush([]);
    fixture.detectChanges();
    begin('x'.repeat(121));
    submit();
    http.expectNone((request) => request.method === 'POST');
    const input: HTMLInputElement = fixture.nativeElement.querySelector('#profile-name');
    input.value = '  Push  ';
    input.dispatchEvent(new Event('input'));
    submit();
    const request = http.expectOne('/api/routines');
    expect(request.request.body).toEqual({ name: 'Push' });
    request.flush({ id: 'r1', name: 'Push', exercises: [] });
  });

  it('does not present a failed load as an empty catalog and allows retrying', () => {
    http.expectOne('/api/routines').flush(null, { status: 500, statusText: 'Failed' });
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('[role="alert"]')).not.toBeNull();
    expect(fixture.nativeElement.textContent).not.toContain('Seu primeiro treino começa aqui');
    button('Atualizar perfis').click();
    http.expectOne('/api/routines').flush([]);
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Seu primeiro treino começa aqui');
  });

  it('preserves the entered name after a failed create without adding a fake profile', () => {
    http.expectOne('/api/routines').flush([]);
    fixture.detectChanges();
    begin('Legs');
    submit();
    http.expectOne('/api/routines').error(new ProgressEvent('error'));
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('#profile-name').value).toBe('Legs');
    expect(fixture.nativeElement.querySelector('.profile-list').children.length).toBe(0);
    expect(fixture.nativeElement.querySelector('[role="alert"]').textContent).toContain(
      'Sem conexão',
    );
    expect(button('Criar perfil').disabled).toBe(false);
  });
});
