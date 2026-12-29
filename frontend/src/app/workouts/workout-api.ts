import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';

export type LoadUnit = 'KG' | 'LBS' | 'PLATES';
export type LoadConvention = 'PER_DUMBBELL' | 'TOTAL_BARBELL' | 'MACHINE_DISPLAY';

export interface IncrementRule {
  type: 'MANUAL' | 'FIXED' | 'TIERED';
  increment: number | null;
  bands: { from: number; increment: number }[];
}

export interface Exercise {
  id: string;
  name: string;
  loadUnit: LoadUnit;
  loadConvention: LoadConvention;
  incrementRule: IncrementRule;
}

export interface ExercisePlan extends Exercise {
  exerciseId: string;
  position: number;
  minReps: number;
  maxReps: number;
  plannedLoad: number;
  plannedReps: number[];
}

export interface Routine {
  id: string;
  name: string;
  createdAt: string;
  updatedAt: string;
  exercises: ExercisePlan[];
  parentId: string | null;
}

export interface SavePlan {
  exerciseId: string;
  numberOfSets: number;
  minReps: number;
  maxReps: number;
  plannedLoad: number;
  plannedReps?: number[];
}

export interface CreateExercise {
  name: string;
  loadUnit: LoadUnit;
  loadConvention: LoadConvention;
  incrementRule: IncrementRule;
}

export const unitLabels: Record<LoadUnit, string> = { KG: 'kg', LBS: 'lbs', PLATES: 'placas' };
export const conventionLabels: Record<LoadConvention, string> = {
  PER_DUMBBELL: 'Por halter',
  TOTAL_BARBELL: 'Total da barra',
  MACHINE_DISPLAY: 'Valor indicado na máquina',
};

@Injectable({ providedIn: 'root' })
export class WorkoutApi {
  private readonly http = inject(HttpClient);

  list(parentId?: string) {
    return this.http.get<Routine[]>('/api/routines', {
      params: parentId ? { parentId } : {},
    });
  }

  create(name: string, parentId?: string) {
    return this.http.post<Routine>('/api/routines', {
      ...(name.trim() ? { name: name.trim() } : {}),
      ...(parentId ? { parentId } : {}),
    });
  }

  get(id: string) {
    return this.http.get<Routine>(this.path(id));
  }

  rename(id: string, name: string) {
    return this.http.put<Routine>(this.path(id), { name: name.trim() });
  }

  exercises() {
    return this.http.get<Exercise[]>('/api/exercises');
  }

  createExercise(request: CreateExercise) {
    return this.http.post<Exercise>('/api/exercises', request);
  }

  save(id: string, request: SavePlan, planId?: string) {
    const url = `${this.path(id)}/exercises`;
    return planId
      ? this.http.put<Routine>(`${url}/${encodeURIComponent(planId)}`, request)
      : this.http.post<Routine>(url, request);
  }

  remove(id: string, planId: string) {
    return this.http.delete<Routine>(`${this.path(id)}/exercises/${encodeURIComponent(planId)}`);
  }

  reorder(id: string, exerciseIds: string[]) {
    return this.http.put<Routine>(`${this.path(id)}/order`, { exerciseIds });
  }

  private path(id: string): string {
    return `/api/routines/${encodeURIComponent(id)}`;
  }
}
