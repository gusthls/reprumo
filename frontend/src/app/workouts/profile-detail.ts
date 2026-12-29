import { Component, DestroyRef, inject, OnInit, signal, viewChildren } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import {
  AbstractControl,
  FormBuilder,
  FormControl,
  ReactiveFormsModule,
  ValidatorFn,
  Validators,
} from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { ErrorStateMatcher } from '@angular/material/core';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInput, MatInputModule } from '@angular/material/input';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatSelect, MatSelectModule } from '@angular/material/select';
import { ActivatedRoute, RouterLink } from '@angular/router';
import {
  catchError,
  EMPTY,
  finalize,
  forkJoin,
  Observable,
  of,
  skip,
  startWith,
  Subject,
  switchMap,
  takeUntil,
  tap,
} from 'rxjs';
import { notBlank } from '../shared/auth-validators';
import {
  conventionLabels,
  Exercise,
  ExercisePlan,
  LoadConvention,
  LoadUnit,
  Routine,
  SavePlan,
  unitLabels,
  WorkoutApi,
} from './workout-api';
import { workoutError } from './workout-errors';

const integerRange = (min: number, max: number) => [
  Validators.required,
  Validators.min(min),
  Validators.max(max),
  Validators.pattern(/^\d+$/),
];

const validPlan: ValidatorFn = (form: AbstractControl) => {
  const { minReps, maxReps, plannedLoad, unit, mode, exerciseId, name } = form.value;
  const errors: Record<string, boolean> = {};
  if (maxReps < minReps) errors['repRange'] = true;
  if (
    !Number.isFinite(plannedLoad) ||
    plannedLoad < 0 ||
    plannedLoad > 999999.999 ||
    !/^\d+(\.\d{1,3})?$/.test(String(plannedLoad)) ||
    (unit === 'PLATES' && !Number.isInteger(plannedLoad))
  )
    errors['load'] = true;
  if (mode === 'existing' && !exerciseId) errors['exercise'] = true;
  if (mode === 'new' && (!name?.trim() || name.trim().length > 120)) errors['name'] = true;
  return Object.keys(errors).length ? errors : null;
};

const groupError = (key: string): ErrorStateMatcher => ({
  isErrorState: (control, form) =>
    !!(
      (control?.touched || form?.submitted) &&
      (control?.invalid || control?.parent?.hasError(key))
    ),
});

@Component({
  selector: 'app-profile-detail',
  imports: [
    ReactiveFormsModule,
    RouterLink,
    MatButtonModule,
    MatFormFieldModule,
    MatInputModule,
    MatProgressBarModule,
    MatSelectModule,
  ],
  templateUrl: './profile-detail.html',
  styleUrl: './workouts.scss',
})
export class ProfileDetail implements OnInit {
  private readonly api = inject(WorkoutApi);
  private readonly route = inject(ActivatedRoute);
  private readonly destroyRef = inject(DestroyRef);
  private readonly fb = inject(FormBuilder).nonNullable;
  private readonly refresh = new Subject<void>();
  private readonly inputs = viewChildren(MatInput);
  private readonly selects = viewChildren(MatSelect);
  protected readonly routine = signal<Routine | null>(null);
  protected readonly catalog = signal<Exercise[]>([]);
  protected readonly children = signal<Routine[]>([]);
  protected readonly loading = signal(true);
  protected readonly saving = signal(false);
  protected readonly error = signal('');
  protected readonly notice = signal('');
  protected readonly renaming = signal(false);
  protected readonly editing = signal(false);
  protected readonly editingPlan = signal<ExercisePlan | null>(null);
  protected readonly removing = signal<string | null>(null);
  protected readonly creatingChild = signal(false);
  protected readonly units = unitLabels;
  protected readonly conventions = conventionLabels;
  protected readonly nameError = groupError('name');
  protected readonly exerciseError = groupError('exercise');
  protected readonly rangeError = groupError('repRange');
  protected readonly loadError = groupError('load');
  protected readonly renameForm = this.fb.group({
    name: ['', [notBlank, Validators.maxLength(120)]],
  });
  protected readonly childForm = this.fb.group({
    name: ['', Validators.maxLength(120)],
  });
  protected readonly form = this.fb.group(
    {
      mode: this.fb.control<'new' | 'existing'>('new'),
      exerciseId: [''],
      name: [''],
      unit: this.fb.control<LoadUnit>('KG'),
      convention: this.fb.control<LoadConvention>('MACHINE_DISPLAY'),
      numberOfSets: [3, integerRange(1, 10)],
      minReps: [8, integerRange(1, 100)],
      maxReps: [12, integerRange(1, 100)],
      plannedLoad: [0, Validators.required],
      plannedReps: this.fb.array<FormControl<number>>([]),
    },
    { validators: validPlan },
  );

  ngOnInit(): void {
    this.form.controls.numberOfSets.valueChanges
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => this.syncReps());
    this.form.controls.minReps.valueChanges
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => this.validateReps());
    this.form.controls.maxReps.valueChanges
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => this.validateReps());
    this.form.controls.unit.valueChanges
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((unit) => {
        if (unit === 'PLATES') this.form.controls.convention.setValue('MACHINE_DISPLAY');
      });
    this.route.paramMap
      .pipe(
        switchMap((params) =>
          this.refresh.pipe(
            startWith(undefined),
            switchMap(() => {
              this.routine.set(null);
              this.editing.set(false);
              this.renaming.set(false);
              this.removing.set(null);
              this.creatingChild.set(false);
              this.children.set([]);
              this.notice.set('');
              this.error.set('');
              this.loading.set(true);
              return forkJoin({
                routine: this.api.get(params.get('id') ?? ''),
                catalog: this.api.exercises(),
                children: this.api.list(params.get('id') ?? ''),
              }).pipe(
                catchError((error: unknown) => {
                  this.error.set(workoutError(error));
                  return EMPTY;
                }),
                finalize(() => this.loading.set(false)),
              );
            }),
          ),
        ),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe(({ routine, catalog, children }) => {
        this.routine.set(routine);
        this.catalog.set(catalog);
        this.children.set(children);
      });
  }

  protected load(): void {
    if (!this.saving()) this.refresh.next();
  }

  protected availableExercises(): Exercise[] {
    const current = new Set(this.routine()?.exercises.map((plan) => plan.exerciseId));
    return this.catalog().filter((exercise) => !current.has(exercise.id));
  }

  protected beginRename(): void {
    this.renameForm.reset({ name: this.routine()?.name ?? '' });
    this.renaming.set(true);
  }

  protected beginChild(): void {
    this.removing.set(null);
    this.childForm.reset();
    this.creatingChild.set(true);
  }

  protected createChild(): void {
    this.childForm.markAllAsTouched();
    const routine = this.routine();
    if (!routine || this.saving()) return;
    if (this.childForm.invalid) {
      this.inputs()
        .find((input) => input.id === 'child-profile-name')
        ?.focus();
      return;
    }
    this.mutate(
      this.api.create(this.childForm.getRawValue().name, routine.id),
      'Treino criado dentro deste perfil. Abra-o para adicionar os exercícios.',
      (child) => this.children.update((children) => [...children, child]),
    );
  }

  protected rename(): void {
    this.renameForm.markAllAsTouched();
    const routine = this.routine();
    if (!routine || this.saving()) return;
    if (this.renameForm.invalid) {
      this.inputs()
        .find((input) => input.id === 'rename-profile')
        ?.focus();
      return;
    }
    this.mutate(
      this.api.rename(routine.id, this.renameForm.getRawValue().name),
      `Nome do ${routine.parentId ? 'treino' : 'perfil'} atualizado.`,
    );
  }

  protected openEditor(plan: ExercisePlan | null = null): void {
    this.error.set('');
    this.notice.set('');
    this.removing.set(null);
    this.editingPlan.set(plan);
    this.form.controls.plannedReps.clear({ emitEvent: false });
    this.form.reset(
      {
        mode: plan ? 'existing' : this.availableExercises().length ? 'existing' : 'new',
        exerciseId: plan?.exerciseId ?? '',
        name: '',
        unit: plan?.loadUnit ?? 'KG',
        convention: plan?.loadConvention ?? 'MACHINE_DISPLAY',
        numberOfSets: plan?.plannedReps.length ?? 3,
        minReps: plan?.minReps ?? 8,
        maxReps: plan?.maxReps ?? 12,
        plannedLoad: plan?.plannedLoad ?? 0,
      },
      { emitEvent: false },
    );
    this.syncReps(plan?.plannedReps);
    this.editing.set(true);
  }

  private syncReps(initial?: number[]): void {
    const count = this.form.controls.numberOfSets.value;
    if (!Number.isInteger(count) || count < 1 || count > 10) return;
    const reps = this.form.controls.plannedReps;
    while (reps.length > count) reps.removeAt(reps.length - 1, { emitEvent: false });
    while (reps.length < count) {
      reps.push(this.fb.control(initial?.[reps.length] ?? this.form.controls.minReps.value), {
        emitEvent: false,
      });
    }
    this.validateReps();
  }

  private validateReps(): void {
    const { minReps, maxReps, plannedReps } = this.form.controls;
    for (const control of plannedReps.controls) {
      control.setValidators(integerRange(minReps.value, maxReps.value));
      control.updateValueAndValidity({ emitEvent: false });
    }
    plannedReps.updateValueAndValidity({ emitEvent: false });
  }

  protected selectExercise(id: string): void {
    const exercise = this.catalog().find((item) => item.id === id);
    if (exercise)
      this.form.patchValue({ unit: exercise.loadUnit, convention: exercise.loadConvention });
  }

  protected changeMode(mode: 'new' | 'existing'): void {
    this.form.controls.mode.setValue(mode);
    if (mode === 'existing') this.selectExercise(this.form.controls.exerciseId.value);
  }

  protected save(): void {
    this.form.markAllAsTouched();
    const routine = this.routine();
    if (!routine || this.saving()) return;
    if (this.form.invalid) {
      if (this.form.hasError('exercise')) {
        this.selects()
          .find((select) => select.ngControl?.name === 'exerciseId')
          ?.focus();
      } else {
        this.inputs()
          .find(
            (input) =>
              input.ngControl?.invalid ||
              (input.id === 'exercise-name' && this.form.hasError('name')) ||
              (input.id === 'max-reps' && this.form.hasError('repRange')) ||
              (input.id === 'planned-load' && this.form.hasError('load')),
          )
          ?.focus();
      }
      return;
    }
    const value = this.form.getRawValue();
    const previous = this.editingPlan();
    const request: SavePlan = {
      exerciseId: value.exerciseId,
      numberOfSets: value.numberOfSets,
      minReps: value.minReps,
      maxReps: value.maxReps,
      plannedLoad: value.plannedLoad,
      plannedReps: value.plannedReps,
    };
    const exercise =
      value.mode === 'new'
        ? this.api
            .createExercise({
              name: value.name.trim(),
              loadUnit: value.unit,
              loadConvention: value.convention,
              incrementRule: { type: 'MANUAL', increment: null, bands: [] },
            })
            .pipe(
              tap((created) => {
                this.catalog.update((catalog) => [...catalog, created]);
                this.form.patchValue({ mode: 'existing', exerciseId: created.id });
                this.notice.set(
                  'Exercício criado no catálogo. Se não for adicionado, selecione-o para tentar novamente, sem criar outro.',
                );
              }),
            )
        : of({ id: value.exerciseId });
    this.mutate(
      exercise.pipe(
        switchMap((item) =>
          this.api.save(routine.id, { ...request, exerciseId: item.id }, previous?.id),
        ),
      ),
      previous ? 'Planejamento atualizado.' : 'Exercício adicionado ao treino.',
    );
  }

  protected remove(plan: ExercisePlan): void {
    const routine = this.routine();
    if (!routine || this.saving() || this.removing() !== plan.id) return;
    this.mutate(
      this.api.remove(routine.id, plan.id),
      `Exercício removido deste ${routine.parentId ? 'treino' : 'perfil'}. Ele continua no seu catálogo.`,
    );
  }

  protected move(plan: ExercisePlan, direction: -1 | 1): void {
    const routine = this.routine();
    if (!routine || this.saving()) return;
    const ids = routine.exercises.map((item) => item.id);
    const index = ids.indexOf(plan.id);
    const target = index + direction;
    if (index < 0 || target < 0 || target >= ids.length) return;
    [ids[index], ids[target]] = [ids[target], ids[index]];
    this.mutate(this.api.reorder(routine.id, ids), 'Ordem dos exercícios atualizada.');
  }

  private mutate(
    request: Observable<Routine>,
    success: string,
    apply: (routine: Routine) => void = (routine) => this.routine.set(routine),
  ): void {
    this.saving.set(true);
    this.error.set('');
    this.notice.set('');
    this.form.disable();
    this.renameForm.disable();
    this.childForm.disable();
    request
      .pipe(
        takeUntil(this.route.paramMap.pipe(skip(1))),
        takeUntilDestroyed(this.destroyRef),
        finalize(() => {
          this.saving.set(false);
          this.form.enable();
          this.renameForm.enable();
          this.childForm.enable();
        }),
      )
      .subscribe({
        next: (routine) => {
          apply(routine);
          this.notice.set(success);
          this.editing.set(false);
          this.editingPlan.set(null);
          this.form.reset();
          this.renaming.set(false);
          this.removing.set(null);
          this.creatingChild.set(false);
        },
        error: (error: unknown) => this.error.set(workoutError(error)),
      });
  }
}
