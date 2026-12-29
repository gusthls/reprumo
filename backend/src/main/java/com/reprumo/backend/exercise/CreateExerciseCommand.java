package com.reprumo.backend.exercise;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import com.fasterxml.jackson.annotation.JsonIgnore;

public record CreateExerciseCommand(
		@NotBlank @Size(max = 120) String name,
		@Size(max = 1000) String description,
		@NotNull LoadConvention loadConvention,
		@NotNull LoadUnit loadUnit,
		@NotNull @Valid IncrementRule incrementRule) {

	public CreateExerciseCommand(String name, String description, LoadConvention loadConvention) {
		this(name, description, loadConvention, LoadUnit.KG,
				new IncrementRule(IncrementRule.Type.MANUAL, null, null));
	}

	public CreateExerciseCommand {
		name = name == null ? null : name.strip();
		description = description == null || description.isBlank() ? null : description.strip();
	}

	@AssertTrue(message = "PLATES represents a machine's whole plate count and requires MACHINE_DISPLAY.")
	@JsonIgnore
	public boolean isLoadConventionConsistent() {
		return loadUnit != LoadUnit.PLATES || loadConvention == LoadConvention.MACHINE_DISPLAY;
	}
}
