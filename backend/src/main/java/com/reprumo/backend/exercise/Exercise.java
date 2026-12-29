package com.reprumo.backend.exercise;

import java.time.Instant;
import java.util.UUID;

public record Exercise(
		UUID id,
		String name,
		String description,
		LoadConvention loadConvention,
		LoadUnit loadUnit,
		IncrementRule incrementRule,
		Instant createdAt,
		Instant updatedAt) {
}
