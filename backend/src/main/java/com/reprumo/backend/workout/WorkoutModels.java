package com.reprumo.backend.workout;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.reprumo.backend.exercise.IncrementRule;
import com.reprumo.backend.exercise.LoadConvention;
import com.reprumo.backend.exercise.LoadUnit;

public final class WorkoutModels {

	private WorkoutModels() {
	}

	public enum SessionStatus { IN_PROGRESS, COMPLETED, CANCELLED }

	public enum ProgressionStatus { PENDING, CONFIRMED, SUPERSEDED }

	public record Routine(UUID id, String name, Instant createdAt, Instant updatedAt, List<Plan> exercises,
			UUID parentId) {
	}

	public record Plan(UUID id, UUID exerciseId, String name, int position, LoadUnit loadUnit,
			LoadConvention loadConvention, int minReps, int maxReps, BigDecimal plannedLoad,
			List<Integer> plannedReps, IncrementRule incrementRule) {
	}

	public record Session(UUID id, UUID routineId, String routineName, SessionStatus status,
			Instant startedAt, Instant finishedAt, List<SessionExercise> exercises) {
	}

	public record SessionSummary(UUID id, UUID routineId, String routineName, SessionStatus status,
			Instant startedAt, Instant finishedAt) {
	}

	public record SessionExercise(UUID id, UUID routineExerciseId, UUID exerciseId, String name, int position,
			LoadUnit loadUnit, LoadConvention loadConvention, int minReps, int maxReps,
			BigDecimal plannedLoad, IncrementRule incrementRule, List<SetResult> sets) {
	}

	public record SetResult(int number, int plannedReps, boolean completed, Integer actualReps, BigDecimal actualLoad) {
	}

	public record Progression(UUID id, UUID routineId, UUID routineExerciseId, UUID sessionExerciseId,
			ProgressionStatus status, BigDecimal previousLoad, BigDecimal suggestedLoad, BigDecimal confirmedLoad,
			boolean userAdjusted, Instant recommendedAt, Instant confirmedAt) {
	}
}
