package com.reprumo.backend.workout;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import com.reprumo.backend.api.DomainException;
import com.reprumo.backend.exercise.Exercise;
import com.reprumo.backend.exercise.ExerciseService;
import com.reprumo.backend.exercise.Loads;
import com.reprumo.backend.workout.WorkoutModels.Plan;
import com.reprumo.backend.workout.WorkoutModels.Progression;
import com.reprumo.backend.workout.WorkoutModels.ProgressionStatus;
import com.reprumo.backend.workout.WorkoutModels.Routine;
import com.reprumo.backend.workout.WorkoutModels.Session;
import com.reprumo.backend.workout.WorkoutModels.SessionExercise;
import com.reprumo.backend.workout.WorkoutModels.SessionStatus;
import com.reprumo.backend.workout.WorkoutModels.SessionSummary;
import com.reprumo.backend.workout.WorkoutModels.SetResult;
import com.reprumo.backend.workout.WorkoutRequests.ConfirmLoad;
import com.reprumo.backend.workout.WorkoutRequests.CreateRoutine;
import com.reprumo.backend.workout.WorkoutRequests.RenameRoutine;
import com.reprumo.backend.workout.WorkoutRequests.Reorder;
import com.reprumo.backend.workout.WorkoutRequests.SavePlan;
import com.reprumo.backend.workout.WorkoutRequests.SaveSet;

@Service
@Validated
@Transactional
public class WorkoutService {

	private final WorkoutRepository repository;
	private final ExerciseService exercises;
	private final Clock clock;

	public WorkoutService(WorkoutRepository repository, ExerciseService exercises, Clock clock) {
		this.repository = repository;
		this.exercises = exercises;
		this.clock = clock;
	}

	public Routine create(UUID userId, @NotNull @Valid CreateRoutine request) {
		repository.lockUser(userId);
		if (request.parentId() != null) {
			if (get(userId, request.parentId()).parentId() != null) {
				throw DomainException.invalid("Create workouts inside a profile, not inside another workout.");
			}
		}
		UUID id = UUID.randomUUID();
		String prefix = request.parentId() == null ? "Perfil " : "Treino ";
		String name = request.name() == null
				? prefix + (repository.routineCount(userId, request.parentId()) + 1) : request.name();
		repository.insertRoutine(userId, id, name, now(), request.parentId());
		return get(userId, id);
	}

	@Transactional(readOnly = true)
	public List<Routine> list(UUID userId) {
		return list(userId, null);
	}

	@Transactional(readOnly = true)
	public List<Routine> list(UUID userId, UUID parentId) {
		if (parentId != null) {
			get(userId, parentId);
		}
		return repository.routines(userId, parentId);
	}

	@Transactional(readOnly = true)
	public Routine get(UUID userId, UUID routineId) {
		return repository.routine(userId, routineId).orElseThrow(DomainException::notFound);
	}

	public Routine rename(UUID userId, UUID routineId, @NotNull @Valid RenameRoutine request) {
		repository.lockRoutine(userId, routineId);
		repository.rename(routineId, request.name(), now());
		return get(userId, routineId);
	}

	public Routine add(UUID userId, UUID routineId, @NotNull @Valid SavePlan request) {
		editable(userId, routineId);
		List<Plan> plans = repository.plans(routineId);
		if (plans.size() >= 100) {
			throw DomainException.conflict("A routine can contain at most 100 exercises.");
		}
		if (plans.stream().anyMatch(plan -> plan.exerciseId().equals(request.exerciseId()))) {
			throw DomainException.conflict("Exercise is already in this routine.");
		}
		Exercise exercise = exercises.get(userId, request.exerciseId());
		repository.insertPlan(routineId, plan(UUID.randomUUID(), plans.size() + 1, exercise, request));
		changed(routineId);
		return get(userId, routineId);
	}

	public Routine update(UUID userId, UUID routineId, UUID planId, @NotNull @Valid SavePlan request) {
		editable(userId, routineId);
		Plan previous = requirePlan(routineId, planId);
		if (!previous.exerciseId().equals(request.exerciseId())) {
			throw DomainException.invalid("Remove and add an exercise to change its identity.");
		}
		repository.updatePlan(plan(planId, previous.position(), exercises.get(userId, request.exerciseId()), request));
		changed(routineId);
		return get(userId, routineId);
	}

	public Routine remove(UUID userId, UUID routineId, UUID planId) {
		editable(userId, routineId);
		requirePlan(routineId, planId);
		changed(routineId);
		repository.removePlan(planId);
		List<Plan> remaining = repository.plans(routineId);
		for (int i = 0; i < remaining.size(); i++) {
			repository.position(remaining.get(i).id(), i + 1);
		}
		return get(userId, routineId);
	}

	public Routine reorder(UUID userId, UUID routineId, @NotNull @Valid Reorder request) {
		editable(userId, routineId);
		List<UUID> current = repository.plans(routineId).stream().map(Plan::id).toList();
		if (request.exerciseIds().size() != current.size()
				|| !new HashSet<>(request.exerciseIds()).equals(new HashSet<>(current))) {
			throw DomainException.invalid("Provide every routine exercise id exactly once.");
		}
		for (int i = 0; i < request.exerciseIds().size(); i++) {
			repository.position(request.exerciseIds().get(i), i + 1);
		}
		changed(routineId);
		return get(userId, routineId);
	}

	public Session start(UUID userId, UUID routineId) {
		editable(userId, routineId);
		Routine routine = get(userId, routineId);
		if (routine.exercises().isEmpty()) {
			throw DomainException.conflict("Add at least one exercise before starting a session.");
		}
		repository.supersede(routineId);
		List<SessionExercise> snapshot = routine.exercises().stream().map(plan -> new SessionExercise(
				UUID.randomUUID(), plan.id(), plan.exerciseId(), plan.name(), plan.position(), plan.loadUnit(),
				plan.loadConvention(), plan.minReps(), plan.maxReps(), plan.plannedLoad(), plan.incrementRule(),
				IntStream.range(0, plan.plannedReps().size())
						.mapToObj(i -> new SetResult(i + 1, plan.plannedReps().get(i), false, null, null)).toList())).toList();
		Session session = new Session(UUID.randomUUID(), routineId, routine.name(), SessionStatus.IN_PROGRESS,
				now(), null, snapshot);
		repository.insertSession(session);
		return session;
	}

	@Transactional(readOnly = true)
	public Session session(UUID userId, UUID sessionId) {
		return repository.session(userId, sessionId).orElseThrow(DomainException::notFound);
	}

	@Transactional(readOnly = true)
	public List<SessionSummary> sessions(UUID userId, UUID routineId) {
		get(userId, routineId);
		return repository.sessions(routineId);
	}

	public Session saveSet(UUID userId, UUID sessionId, UUID exerciseId, int number, @NotNull @Valid SaveSet request) {
		Session session = lockedSession(userId, sessionId);
		requireActive(session);
		SessionExercise exercise = session.exercises().stream().filter(item -> item.id().equals(exerciseId))
				.findFirst().orElseThrow(DomainException::notFound);
		SetResult previous = exercise.sets().stream().filter(set -> set.number() == number)
				.findFirst().orElseThrow(DomainException::notFound);
		Integer reps = null;
		BigDecimal load = null;
		if (request.completed()) {
			reps = request.actualReps() != null ? request.actualReps()
					: previous.actualReps() != null ? previous.actualReps() : previous.plannedReps();
			load = request.actualLoad() != null ? request.actualLoad()
					: previous.actualLoad() != null ? previous.actualLoad() : exercise.plannedLoad();
			Loads.validate(exercise.loadUnit(), load);
		}
		repository.saveSet(exerciseId, new SetResult(number, previous.plannedReps(), request.completed(), reps, load));
		return session(userId, sessionId);
	}

	public Session finish(UUID userId, UUID sessionId) {
		Session session = lockedSession(userId, sessionId);
		if (session.status() == SessionStatus.COMPLETED) {
			return session;
		}
		requireActive(session);
		for (SessionExercise exercise : session.exercises()) {
			if (exercise.sets().stream().allMatch(set -> set.completed()
					&& set.actualReps() >= set.plannedReps()
					&& set.actualLoad().compareTo(exercise.plannedLoad()) == 0)) {
				progress(session.routineId(), exercise);
			}
		}
		repository.finish(sessionId, SessionStatus.COMPLETED, now());
		repository.touch(session.routineId(), now());
		return session(userId, sessionId);
	}

	public Session cancel(UUID userId, UUID sessionId) {
		Session session = lockedSession(userId, sessionId);
		if (session.status() == SessionStatus.CANCELLED) {
			return session;
		}
		requireActive(session);
		repository.finish(sessionId, SessionStatus.CANCELLED, now());
		return session(userId, sessionId);
	}

	@Transactional(readOnly = true)
	public List<Progression> progressions(UUID userId, UUID routineId) {
		get(userId, routineId);
		return repository.progressions(routineId);
	}

	public Progression confirm(UUID userId, UUID progressionId, @NotNull @Valid ConfirmLoad request) {
		Progression initial = repository.progression(userId, progressionId).orElseThrow(DomainException::notFound);
		repository.lockRoutine(userId, initial.routineId());
		Progression progression = repository.progression(userId, progressionId).orElseThrow(DomainException::notFound);
		BigDecimal load = request.load() != null ? request.load() : progression.suggestedLoad();
		if (progression.status() == ProgressionStatus.CONFIRMED) {
			if (request.load() == null || load.compareTo(progression.confirmedLoad()) == 0) {
				return progression;
			}
			throw DomainException.conflict("Progression was already confirmed with a different load.");
		}
		if (progression.status() != ProgressionStatus.PENDING) {
			throw DomainException.conflict("This recommendation was superseded by a new session or plan.");
		}
		if (repository.activeSession(progression.routineId())) {
			throw DomainException.conflict("Finish or cancel the current session first.");
		}
		Plan plan = requirePlan(progression.routineId(), progression.routineExerciseId());
		Loads.validate(plan.loadUnit(), load);
		if (load.compareTo(progression.previousLoad()) <= 0) {
			throw DomainException.invalid("A confirmed progression must increase the previous load.");
		}
		repository.updateTargets(plan.id(), load, Collections.nCopies(plan.plannedReps().size(), plan.minReps()));
		repository.confirm(progressionId, load,
				progression.suggestedLoad() == null || load.compareTo(progression.suggestedLoad()) != 0, now());
		repository.touch(progression.routineId(), now());
		return repository.progression(userId, progressionId).orElseThrow(DomainException::notFound);
	}

	private void progress(UUID routineId, SessionExercise exercise) {
		List<Integer> reps = new ArrayList<>(exercise.sets().stream().map(SetResult::plannedReps).toList());
		int selected = -1;
		for (int i = 0; i < reps.size(); i++) {
			if (reps.get(i) < exercise.maxReps() && (selected < 0 || reps.get(i) < reps.get(selected))) {
				selected = i;
			}
		}
		if (selected >= 0) {
			reps.set(selected, reps.get(selected) + 1);
			repository.updateTargets(exercise.routineExerciseId(), exercise.plannedLoad(), reps);
			return;
		}
		BigDecimal suggested = exercise.incrementRule().suggestedLoad(exercise.plannedLoad());
		if (suggested != null && suggested.compareTo(Loads.MAX) > 0) {
			throw DomainException.conflict("Suggested load exceeds 999999.999. Cancel this session and adjust the plan.");
		}
		repository.insertProgression(new Progression(UUID.randomUUID(), routineId, exercise.routineExerciseId(),
				exercise.id(), ProgressionStatus.PENDING, exercise.plannedLoad(), suggested, null, false, now(), null));
	}

	private Session lockedSession(UUID userId, UUID sessionId) {
		Session initial = session(userId, sessionId);
		repository.lockRoutine(userId, initial.routineId());
		return session(userId, sessionId);
	}

	private void editable(UUID userId, UUID routineId) {
		repository.lockRoutine(userId, routineId);
		if (repository.activeSession(routineId)) {
			throw DomainException.conflict("Finish or cancel the current session before changing the plan.");
		}
	}

	private void requireActive(Session session) {
		if (session.status() != SessionStatus.IN_PROGRESS) {
			throw DomainException.conflict("Completed or cancelled sessions cannot be changed.");
		}
	}

	private Plan requirePlan(UUID routineId, UUID planId) {
		return repository.plans(routineId).stream().filter(plan -> plan.id().equals(planId))
				.findFirst().orElseThrow(DomainException::notFound);
	}

	private Plan plan(UUID id, int position, Exercise exercise, SavePlan request) {
		Loads.validate(exercise.loadUnit(), request.plannedLoad());
		List<Integer> reps = request.plannedReps() == null
				? Collections.nCopies(request.numberOfSets(), request.minReps()) : List.copyOf(request.plannedReps());
		return new Plan(id, exercise.id(), exercise.name(), position, exercise.loadUnit(), exercise.loadConvention(),
				request.minReps(), request.maxReps(), request.plannedLoad(), reps, exercise.incrementRule());
	}

	private void changed(UUID routineId) {
		repository.supersede(routineId);
		repository.touch(routineId, now());
	}

	private Instant now() {
		return clock.instant().truncatedTo(ChronoUnit.MICROS);
	}
}
