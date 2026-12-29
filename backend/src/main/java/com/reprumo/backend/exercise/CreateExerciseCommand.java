package com.reprumo.backend.exercise;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateExerciseCommand(
		@NotBlank @Size(max = 120) String name,
		@Size(max = 1000) String description,
		@NotNull LoadConvention loadConvention) {

	public CreateExerciseCommand {
		name = name == null ? null : name.strip();
		description = description == null || description.isBlank() ? null : description.strip();
	}
}
