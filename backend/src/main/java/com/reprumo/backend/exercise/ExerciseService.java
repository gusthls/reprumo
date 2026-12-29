package com.reprumo.backend.exercise;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

@Service
@Validated
public class ExerciseService {

	private final ExerciseRepository repository;
	private final Clock clock;

	public ExerciseService(ExerciseRepository repository, Clock clock) {
		this.repository = repository;
		this.clock = clock;
	}

	@Transactional
	public Exercise create(@NotNull @Valid CreateExerciseCommand command) {
		Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
		Exercise exercise = new Exercise(UUID.randomUUID(), command.name(), command.description(),
				command.loadConvention(), LoadUnit.KG, now, now);
		repository.insert(exercise);
		return exercise;
	}
}
