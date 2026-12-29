import { Component, DestroyRef, inject, OnInit, signal, viewChild } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInput, MatInputModule } from '@angular/material/input';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { RouterLink } from '@angular/router';
import { finalize } from 'rxjs';
import { Routine, WorkoutApi } from './workout-api';
import { workoutError } from './workout-errors';

@Component({
  selector: 'app-profiles',
  imports: [
    ReactiveFormsModule,
    RouterLink,
    MatButtonModule,
    MatFormFieldModule,
    MatInputModule,
    MatProgressBarModule,
  ],
  templateUrl: './profiles.html',
  styleUrl: './workouts.scss',
})
export class Profiles implements OnInit {
  private readonly api = inject(WorkoutApi);
  private readonly destroyRef = inject(DestroyRef);
  private readonly nameInput = viewChild(MatInput);
  protected readonly routines = signal<Routine[]>([]);
  protected readonly loading = signal(true);
  protected readonly saving = signal(false);
  protected readonly creating = signal(false);
  protected readonly error = signal('');
  protected readonly notice = signal('');
  protected readonly form = inject(FormBuilder).nonNullable.group({
    name: ['', Validators.maxLength(120)],
  });

  ngOnInit(): void {
    this.load();
  }

  protected load(): void {
    if (this.saving()) return;
    this.loading.set(true);
    this.error.set('');
    this.api
      .list()
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.loading.set(false)),
      )
      .subscribe({
        next: (routines) => this.routines.set(routines),
        error: (error: unknown) => this.error.set(workoutError(error)),
      });
  }

  protected create(): void {
    if (this.saving() || this.loading()) return;
    this.form.markAllAsTouched();
    if (this.form.invalid) {
      this.nameInput()?.focus();
      return;
    }
    this.error.set('');
    this.notice.set('');
    this.saving.set(true);
    this.form.disable();
    this.api
      .create(this.form.getRawValue().name)
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => {
          this.saving.set(false);
          this.form.enable();
        }),
      )
      .subscribe({
        next: (routine) => {
          this.routines.update((routines) => [...routines, routine]);
          this.form.reset();
          this.creating.set(false);
          this.notice.set(`${routine.name} criado. Abra o perfil para organizar seus treinos.`);
        },
        error: (error: unknown) => this.error.set(workoutError(error)),
      });
  }
}
