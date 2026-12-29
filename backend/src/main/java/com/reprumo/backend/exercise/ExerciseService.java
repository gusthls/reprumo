package com.reprumo.backend.exercise;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;
import com.reprumo.backend.api.DomainException;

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
	public Exercise create(@NotNull UUID userId, @NotNull @Valid CreateExerciseCommand command) {
		Loads.validateRule(command.loadUnit(), command.incrementRule());
		Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
		Exercise exercise = new Exercise(UUID.randomUUID(), command.name(), command.description(),
				command.loadConvention(), command.loadUnit(), command.incrementRule(), now, now);
		repository.insert(userId, exercise);
		return exercise;
	}

	@Transactional(readOnly = true)
	public List<Exercise> list(UUID userId) {
		return repository.list(userId);
	}

	@Transactional(readOnly = true)
	public Exercise get(UUID userId, UUID id) {
		return repository.findById(userId, id).orElseThrow(DomainException::notFound);
	}

	@Transactional
	public Exercise update(@NotNull UUID userId, @NotNull UUID id, @NotNull @Valid CreateExerciseCommand command) {
		Exercise existing = get(userId, id);
		if (existing.loadUnit() != command.loadUnit() || existing.loadConvention() != command.loadConvention()) {
			throw DomainException.conflict("Unit and load convention cannot change. Create a different exercise instead.");
		}
		Loads.validateRule(command.loadUnit(), command.incrementRule());
		Exercise updated = new Exercise(id, command.name(), command.description(), existing.loadConvention(),
				existing.loadUnit(), command.incrementRule(), existing.createdAt(),
				clock.instant().truncatedTo(ChronoUnit.MICROS));
		repository.update(userId, updated);
		return updated;
	}
}
