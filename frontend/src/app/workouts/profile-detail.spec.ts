import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { MatSelectHarness } from '@angular/material/select/testing';
import { TestbedHarnessEnvironment } from '@angular/cdk/testing/testbed';
import { provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { Exercise, ExercisePlan, Routine } from './workout-api';
import { ProfileDetail } from './profile-detail';

const exercise: Exercise = {
  id: 'e1',
  name: 'Supino',
  loadUnit: 'KG',
  loadConvention: 'TOTAL_BARBELL',
  incrementRule: { type: 'MANUAL', increment: null, bands: [] },
};
const plan: ExercisePlan = {
  ...exercise,
  id: 'p1',
  exerciseId: exercise.id,
  position: 1,
  minReps: 8,
  maxReps: 12,
  plannedLoad: 20,
  plannedReps: [9, 8, 8],
};
const profile: Routine = {
  id: 'r1',
  name: 'Impactus',
  createdAt: '2026-12-29T00:00:00Z',
  updatedAt: '2026-12-29T00:00:00Z',
  exercises: [],
  parentId: null,
};
const routine: Routine = { ...profile, name: 'Push', parentId: 'gym' };

describe('Workout profile detail', () => {
  let http: HttpTestingController;
  let harness: RouterTestingHarness;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([{ path: 'treinos/:id', component: ProfileDetail }]),
      ],
    });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  function root(): HTMLElement {
    if (!harness.routeNativeElement) throw new Error('Profile not rendered');
    return harness.routeNativeElement;
  }

  function button(text: string): HTMLButtonElement {
    const found = [...root().querySelectorAll('button')].find(
      (item) => item.textContent?.trim() === text,
    );
    if (!found) throw new Error(`Missing button: ${text}`);
    return found;
  }

  function input(id: string, value: string): void {
    const element = root().querySelector<HTMLInputElement>(`#${id}`);
    if (!element) throw new Error(`Missing input: ${id}`);
    element.value = value;
    element.dispatchEvent(new Event('input'));
  }

  function submit(): void {
    root()
      .querySelector('form')
      ?.dispatchEvent(new Event('submit', { cancelable: true }));
    harness.detectChanges();
  }

  async function render(
    plans: ExercisePlan[] = [],
    catalog: Exercise[] = [],
    children: Routine[] = [],
    current: Routine = routine,
  ): Promise<void> {
    harness = await RouterTestingHarness.create('/treinos/r1');
    http.expectOne('/api/routines/r1').flush({ ...current, exercises: plans });
    http.expectOne('/api/exercises').flush(catalog);
    http.expectOne('/api/routines?parentId=r1').flush(children);
    harness.detectChanges();
  }

  async function select(control: string, text: string | RegExp): Promise<void> {
    const loader = TestbedHarnessEnvironment.loader(harness.fixture);
    const select = await loader.getHarness(
      MatSelectHarness.with({ selector: `[formControlName="${control}"]` }),
    );
    await select.open();
    await select.clickOptions({ text });
  }

  it('offers only workout creation in an empty root profile, not exercise creation', async () => {
    await render([], [], [], profile);
    expect(button('Novo treino').disabled).toBe(false);
    expect(root().textContent).not.toContain('Adicionar exercício');
    expect(root().textContent).not.toContain('Quais exercícios você vai fazer?');
    expect(root().querySelector('.exercise-list')).toBeNull();
    expect(root().querySelector('.eyebrow')?.textContent).toBe('Perfil');
    expect(root().querySelector('.page-heading p:last-child')?.textContent).toContain('0 treinos');
  });

  it('offers only exercise management inside a workout, without another workout level', async () => {
    await render();
    expect(button('Adicionar exercício').disabled).toBe(false);
    expect(root().querySelector('.child-profiles')).toBeNull();
    expect(root().textContent).not.toContain('Novo treino');
    expect(root().textContent).not.toContain('treinos internos');
    expect(root().querySelector('.eyebrow')?.textContent).toBe('Treino');
    expect(root().querySelector('.back-link')?.textContent).toContain('Voltar ao perfil');
  });

  it('keeps legacy root exercises editable without offering new exercises in the profile', async () => {
    await render([plan], [exercise], [], profile);
    expect(root().textContent).toContain('Exercícios cadastrados anteriormente');
    expect(root().textContent).not.toContain('Adicionar exercício');
    button('Editar').click();
    harness.detectChanges();
    input('planned-load', '22');
    submit();
    const request = http.expectOne('/api/routines/r1/exercises/p1');
    expect(request.request.body.plannedReps).toEqual([9, 8, 8]);
    request.flush({ ...profile, exercises: [{ ...plan, plannedLoad: 22 }] });
    harness.detectChanges();
    expect(root().querySelector('.exercise-list')?.textContent).toContain('22');
    expect(root().textContent).not.toContain('Adicionar exercício');
  });

  it('keeps older deeper workouts accessible without allowing another child to be created', async () => {
    await render([], [], [{ ...routine, id: 'legacy', name: 'Antigo', parentId: 'r1' }]);
    expect(root().querySelector('a[href="/treinos/legacy"]')?.textContent).toContain('Antigo');
    expect(root().textContent).toContain('Treinos cadastrados anteriormente');
    expect(
      [...root().querySelectorAll('button')].some(
        (item) => item.textContent?.trim() === 'Novo treino',
      ),
    ).toBe(false);
    expect(button('Adicionar exercício').disabled).toBe(false);
  });

  it('creates an exercise inside a profile and associates the returned exercise id with its plan', async () => {
    await render();
    button('Adicionar exercício').click();
    harness.detectChanges();
    input('exercise-name', '  Supino  ');
    input('number-of-sets', '10');
    input('min-reps', '6');
    input('max-reps', '10');
    input('planned-load', '20.125');
    submit();
    submit();
    const create = http.expectOne('/api/exercises');
    expect(create.request.body).toEqual({
      name: 'Supino',
      loadUnit: 'KG',
      loadConvention: 'MACHINE_DISPLAY',
      incrementRule: { type: 'MANUAL', increment: null, bands: [] },
    });
    create.flush(exercise);
    const add = http.expectOne('/api/routines/r1/exercises');
    expect(add.request.method).toBe('POST');
    expect(add.request.body).toEqual({
      exerciseId: 'e1',
      numberOfSets: 10,
      minReps: 6,
      maxReps: 10,
      plannedLoad: 20.125,
      plannedReps: Array(10).fill(8),
    });
    add.flush({ ...routine, exercises: [plan] });
    harness.detectChanges();
    expect(root().querySelector('.exercise-list')?.textContent).toContain('Supino');
    expect(root().querySelector('form')).toBeNull();
  });

  it('creates a child under the open profile and preserves the parent heading and exercises', async () => {
    await render([plan], [], [], profile);
    button('Novo treino').click();
    harness.detectChanges();
    input('child-profile-name', '  Push  ');
    submit();
    submit();
    const request = http.expectOne('/api/routines');
    expect(request.request.body).toEqual({ name: 'Push', parentId: 'r1' });
    const child = { ...routine, id: 'push', name: 'Push', parentId: 'r1' };
    request.flush(child);
    harness.detectChanges();
    expect(root().querySelector('h1')?.textContent).toBe('Impactus');
    expect(root().querySelector('a[href="/treinos/push"]')?.textContent).toContain('Push');
    expect(root().querySelector('.exercise-list')?.textContent).toContain('Supino');
    root().querySelector<HTMLAnchorElement>('a[href="/treinos/push"]')?.click();
    await harness.fixture.whenStable();
    http.expectOne('/api/routines/push').flush(child);
    http.expectOne('/api/exercises').flush([]);
    http.expectOne('/api/routines?parentId=push').flush([]);
    harness.detectChanges();
    expect(root().querySelector('h1')?.textContent).toBe('Push');
    expect(root().querySelector('.back-link')?.getAttribute('href')).toBe('/treinos/r1');
  });

  it('creates a default-named child and keeps the form available when the request fails', async () => {
    await render([], [], [], profile);
    button('Novo treino').click();
    harness.detectChanges();
    submit();
    const request = http.expectOne('/api/routines');
    expect(request.request.body).toEqual({ parentId: 'r1' });
    request.flush(null, { status: 500, statusText: 'Failed' });
    harness.detectChanges();
    expect(root().querySelector('.child-profiles .profile-list')?.children.length).toBe(0);
    expect(button('Criar treino').disabled).toBe(false);
    submit();
    http
      .expectOne('/api/routines')
      .flush({ ...routine, id: 'child', name: 'Treino 1', parentId: 'r1' });
    harness.detectChanges();
    expect(root().querySelector('a[href="/treinos/child"]')?.textContent).toContain('Treino 1');
  });

  it('loads only the children of the open profile and links them under their parent', async () => {
    await render(
      [],
      [],
      [
        { ...routine, id: 'push', name: 'Push', parentId: 'r1' },
        { ...routine, id: 'pull', name: 'Pull', parentId: 'r1' },
      ],
      profile,
    );
    expect(root().querySelector('.child-profiles')?.textContent).toContain('Push');
    expect(root().querySelector('.child-profiles')?.textContent).toContain('Pull');
  });
  it('reuses an existing exercise with its own unit and convention without creating another', async () => {
    await render([], [{ ...exercise, loadUnit: 'LBS' }]);
    button('Adicionar exercício').click();
    harness.detectChanges();
    await select('exerciseId', /Supino/);
    input('number-of-sets', '1');
    submit();
    http.expectNone((request) => request.method === 'POST' && request.url === '/api/exercises');
    const add = http.expectOne('/api/routines/r1/exercises');
    expect(add.request.body).toEqual({
      exerciseId: 'e1',
      numberOfSets: 1,
      minReps: 8,
      maxReps: 12,
      plannedLoad: 0,
      plannedReps: [8],
    });
    add.flush({ ...routine, exercises: [{ ...plan, loadUnit: 'LBS' }] });
    harness.detectChanges();
    expect(root().textContent).toContain('lbs');
  });

  it('restores the catalog unit after switching back from the new-exercise form', async () => {
    await render([], [exercise]);
    button('Adicionar exercício').click();
    harness.detectChanges();
    await select('exerciseId', /Supino/);
    button('Novo exercício').click();
    harness.detectChanges();
    await select('unit', 'Placas');
    input('planned-load', '1.5');
    button('Do meu catálogo').click();
    harness.detectChanges();
    expect(root().textContent).toContain('Carga planejada (kg)');
    submit();
    expect([...root().querySelectorAll('mat-error')].map((element) => element.textContent)).toEqual(
      [],
    );
    const request = http.expectOne('/api/routines/r1/exercises');
    expect(request.request.body.plannedLoad).toBe(1.5);
    request.flush({ ...routine, exercises: [plan] });
  });

  it('focuses and associates the name error without sending an empty exercise', async () => {
    await render();
    button('Adicionar exercício').click();
    harness.detectChanges();
    input('exercise-name', '   ');
    submit();
    const name = root().querySelector<HTMLInputElement>('#exercise-name');
    expect(document.activeElement).toBe(name);
    expect(name?.getAttribute('aria-invalid')).toBe('true');
    expect(name?.getAttribute('aria-describedby')).toBeTruthy();
    http.expectNone((request) => request.method === 'POST');
  });

  it.each([
    ['number-of-sets', '0'],
    ['number-of-sets', '11'],
    ['number-of-sets', '1.5'],
    ['min-reps', '0'],
    ['max-reps', '101'],
    ['max-reps', '7'],
    ['planned-load', '-1'],
    ['planned-load', '1.1234'],
    ['planned-load', '1000000'],
    ['planned-load', ''],
  ])('does not send an invalid plan (%s=%s)', async (id, value) => {
    await render();
    button('Adicionar exercício').click();
    harness.detectChanges();
    input('exercise-name', 'Supino');
    input(id, value);
    submit();
    expect(root().textContent).toMatch(/inteiro|mínimas|carga|Carga/);
    http.expectNone((request) => request.method === 'POST');
  });

  it('requires whole plate counts and fixes their convention to the machine display', async () => {
    await render();
    button('Adicionar exercício').click();
    harness.detectChanges();
    input('exercise-name', 'Polia');
    await select('convention', 'Por halter');
    await select('unit', 'Placas');
    input('planned-load', '1.5');
    submit();
    http.expectNone((request) => request.method === 'POST');
    expect(root().textContent).toContain('Placas devem ser inteiras');
    input('planned-load', '2');
    submit();
    const create = http.expectOne('/api/exercises');
    expect(create.request.body.loadConvention).toBe('MACHINE_DISPLAY');
    expect(create.request.body.loadUnit).toBe('PLATES');
    create.flush({ ...exercise, loadUnit: 'PLATES', loadConvention: 'MACHINE_DISPLAY' });
    http.expectOne('/api/routines/r1/exercises').flush({ ...routine, exercises: [plan] });
  });

  it('retries only the association after creation succeeds but adding to the profile fails', async () => {
    await render();
    button('Adicionar exercício').click();
    harness.detectChanges();
    input('exercise-name', 'Supino');
    submit();
    http.expectOne('/api/exercises').flush(exercise);
    http
      .expectOne('/api/routines/r1/exercises')
      .flush(null, { status: 409, statusText: 'Conflict' });
    harness.detectChanges();
    expect(root().querySelector('[role="status"]')?.textContent).toContain(
      'Exercício criado no catálogo',
    );
    expect(root().querySelector('[role="alert"]')?.textContent).toContain(
      'Não foi possível alterar',
    );
    submit();
    http.expectNone((request) => request.method === 'POST' && request.url === '/api/exercises');
    const add = http.expectOne('/api/routines/r1/exercises');
    expect(add.request.body.exerciseId).toBe('e1');
    add.flush({ ...routine, exercises: [plan] });
  });

  it('preserves progressed rep targets when editing only the planned load', async () => {
    await render([plan], [exercise]);
    button('Editar').click();
    harness.detectChanges();
    input('planned-load', '22');
    submit();
    const request = http.expectOne('/api/routines/r1/exercises/p1');
    expect(request.request.method).toBe('PUT');
    expect(request.request.body.plannedReps).toEqual([9, 8, 8]);
    expect(request.request.body.plannedLoad).toBe(22);
    request.flush({ ...routine, exercises: [{ ...plan, plannedLoad: 22 }] });
  });

  it('uses custom starting reps for every set and reloads them without marking any session complete', async () => {
    await render([], [exercise]);
    button('Adicionar exercício').click();
    harness.detectChanges();
    await select('exerciseId', /Supino/);
    input('set-reps-0', '11');
    input('set-reps-1', '10');
    input('set-reps-2', '9');
    submit();
    const request = http.expectOne('/api/routines/r1/exercises');
    expect(request.request.body.plannedReps).toEqual([11, 10, 9]);
    expect(request.request.body).not.toHaveProperty('actualReps');
    expect(request.request.body).not.toHaveProperty('completed');
    request.flush({ ...routine, exercises: [{ ...plan, plannedReps: [11, 10, 9] }] });
    harness.detectChanges();
    expect(root().textContent).toContain('11 / 10 / 9 reps');
    button('Editar').click();
    harness.detectChanges();
    expect(root().querySelector<HTMLInputElement>('#set-reps-0')?.value).toBe('11');
    expect(root().querySelector<HTMLInputElement>('#set-reps-1')?.value).toBe('10');
    expect(root().querySelector<HTMLInputElement>('#set-reps-2')?.value).toBe('9');
    http.expectNone((item) => item.url.includes('/sessions'));
  });

  it.each(['7', '13', '8.5', ''])(
    'rejects invalid starting reps (%s) and focuses the affected set',
    async (value) => {
      await render([plan], [exercise]);
      button('Editar').click();
      harness.detectChanges();
      input('set-reps-1', value);
      submit();
      const field = root().querySelector<HTMLInputElement>('#set-reps-1');
      http.expectNone((request) => request.method === 'PUT');
      expect(field).not.toBeNull();
      expect(document.activeElement).toBe(field);
      const description = field?.getAttribute('aria-describedby');
      expect(description).toBeTruthy();
      expect(root().querySelector(`[id="${description}"]`)?.textContent).toContain(
        'Use reps inteiras',
      );
    },
  );

  it('preserves entered reps on set-count and range changes instead of silently clamping them', async () => {
    await render([plan], [exercise]);
    button('Editar').click();
    harness.detectChanges();
    input('set-reps-0', '11');
    input('number-of-sets', '4');
    harness.detectChanges();
    expect(root().querySelector<HTMLInputElement>('#set-reps-0')?.value).toBe('11');
    expect(root().querySelector<HTMLInputElement>('#set-reps-3')?.value).toBe('8');
    input('max-reps', '10');
    submit();
    http.expectNone((request) => request.method === 'PUT');
    expect(root().querySelector<HTMLInputElement>('#set-reps-0')?.value).toBe('11');
    input('set-reps-0', '10');
    submit();
    const request = http.expectOne('/api/routines/r1/exercises/p1');
    expect(request.request.body.plannedReps).toEqual([10, 8, 8, 8]);
    request.flush({ ...routine, exercises: [{ ...plan, plannedReps: [10, 8, 8, 8] }] });
  });

  it('keeps entered targets when reducing the set count instead of resetting to minimum', async () => {
    await render([plan], [exercise]);
    button('Editar').click();
    harness.detectChanges();
    input('number-of-sets', '2');
    submit();
    const request = http.expectOne('/api/routines/r1/exercises/p1');
    expect(request.request.body.numberOfSets).toBe(2);
    expect(request.request.body.plannedReps).toEqual([9, 8]);
    request.flush({ ...routine, exercises: [{ ...plan, plannedReps: [9, 8] }] });
  });

  it('reorders using plan ids, waits for the server and keeps the old order on failure', async () => {
    const second = { ...plan, id: 'p2', exerciseId: 'e2', name: 'Remada', position: 2 };
    await render([plan, second]);
    root().querySelector<HTMLButtonElement>('[aria-label="Mover Supino para baixo"]')?.click();
    const request = http.expectOne('/api/routines/r1/order');
    expect(request.request.body).toEqual({ exerciseIds: ['p2', 'p1'] });
    expect(root().querySelector('.exercise-list li h2')?.textContent).toBe('Supino');
    request.flush(null, { status: 409, statusText: 'Conflict' });
    harness.detectChanges();
    expect(root().querySelector('.exercise-list li h2')?.textContent).toBe('Supino');
    root().querySelector<HTMLButtonElement>('[aria-label="Mover Supino para baixo"]')?.click();
    http.expectOne('/api/routines/r1/order').flush({ ...routine, exercises: [second, plan] });
    harness.detectChanges();
    expect(root().querySelector('.exercise-list li h2')?.textContent).toBe('Remada');
  });

  it('removes only after confirmation and preserves the list if the server refuses', async () => {
    await render([plan], [exercise]);
    button('Remover').click();
    harness.detectChanges();
    http.expectNone((request) => request.method === 'DELETE');
    button('Manter exercício').click();
    harness.detectChanges();
    http.expectNone((request) => request.method === 'DELETE');
    button('Remover').click();
    harness.detectChanges();
    button('Confirmar remoção').click();
    http
      .expectOne('/api/routines/r1/exercises/p1')
      .flush(null, { status: 500, statusText: 'Failed' });
    harness.detectChanges();
    expect(root().querySelector('.exercise-list')?.textContent).toContain('Supino');
    button('Confirmar remoção').click();
    http.expectOne('/api/routines/r1/exercises/p1').flush(routine);
    harness.detectChanges();
    expect(root().querySelector('.exercise-list')?.children.length).toBe(0);
    http.expectNone((request) => request.url === '/api/exercises/e1');
  });

  it('renames a profile, rejects a blank name and trims the submitted value', async () => {
    await render([], [], [], profile);
    button('Renomear').click();
    harness.detectChanges();
    input('rename-profile', '   ');
    submit();
    http.expectNone((request) => request.method === 'PUT');
    input('rename-profile', '  Pull  ');
    submit();
    const request = http.expectOne('/api/routines/r1');
    expect(request.request.body).toEqual({ name: 'Pull' });
    request.flush({ ...profile, name: 'Pull' });
    harness.detectChanges();
    expect(root().querySelector('h1')?.textContent).toBe('Pull');
  });

  it('loads a different route without displaying the previous profile while it is pending', async () => {
    await render([plan]);
    await harness.navigateByUrl('/treinos/r2');
    expect(root().textContent).not.toContain('Supino');
    http.expectOne('/api/routines/r2').flush(null, { status: 404, statusText: 'Not Found' });
    http.expectOne('/api/exercises');
    http.expectOne('/api/routines?parentId=r2');
    harness.detectChanges();
    expect(root().querySelector('[role="alert"]')?.textContent).toContain('não encontrado');
  });

  it('does not replace another profile with a late mutation from the previous route', async () => {
    await render([plan]);
    button('Editar').click();
    harness.detectChanges();
    input('planned-load', '25');
    submit();
    const pending = http.expectOne('/api/routines/r1/exercises/p1');
    await harness.navigateByUrl('/treinos/r2');
    expect(pending.cancelled).toBe(true);
    http.expectOne('/api/routines/r2').flush({ ...routine, id: 'r2', name: 'Pull' });
    http.expectOne('/api/exercises').flush([]);
    http.expectOne('/api/routines?parentId=r2').flush([]);
    harness.detectChanges();
    expect(root().querySelector('h1')?.textContent).toBe('Pull');
  });
});
