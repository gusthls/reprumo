package com.reprumo.backend.workout;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import com.fasterxml.jackson.annotation.JsonIgnore;

public final class WorkoutRequests {

	private WorkoutRequests() {
	}

	public record CreateRoutine(@Size(max = 120) String name, UUID parentId) {
		public CreateRoutine(String name) {
			this(name, null);
		}

		public CreateRoutine {
			name = name == null || name.isBlank() ? null : name.strip();
		}
	}

	public record RenameRoutine(@NotBlank @Size(max = 120) String name) {
		public RenameRoutine {
			name = name == null ? null : name.strip();
		}
	}

	public record SavePlan(
			@NotNull UUID exerciseId,
			@Min(1) @Max(10) int numberOfSets,
			@Min(1) @Max(100) int minReps,
			@Min(1) @Max(100) int maxReps,
			@NotNull @DecimalMin("0") @Digits(integer = 6, fraction = 3) BigDecimal plannedLoad,
			@Size(min = 1, max = 10) List<@NotNull @Min(1) @Max(100) Integer> plannedReps) {

		@AssertTrue(message = "Maximum reps must be at least minimum reps; planned reps must match the set count and configured range.")
		@JsonIgnore
		public boolean isConsistent() {
			return maxReps >= minReps && (plannedReps == null || (plannedReps.size() == numberOfSets
					&& plannedReps.stream().allMatch(reps -> reps != null && reps >= minReps && reps <= maxReps)));
		}
	}

	public record Reorder(@NotNull @Size(min = 1, max = 100) List<@NotNull UUID> exerciseIds) {
	}

	public record SaveSet(
			@NotNull Boolean completed,
			@Min(0) @Max(100) Integer actualReps,
			@DecimalMin("0") @Digits(integer = 6, fraction = 3) BigDecimal actualLoad) {

		@AssertTrue(message = "Pending sets cannot contain actual reps or load.")
		@JsonIgnore
		public boolean isConsistent() {
			return !Boolean.FALSE.equals(completed) || (actualReps == null && actualLoad == null);
		}
	}

	public record ConfirmLoad(@DecimalMin("0") @Digits(integer = 6, fraction = 3) BigDecimal load) {
	}
}
