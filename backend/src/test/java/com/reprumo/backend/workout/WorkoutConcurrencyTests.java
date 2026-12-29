package com.reprumo.backend.workout;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;

import com.reprumo.backend.api.DomainException;
import com.reprumo.backend.exercise.CreateExerciseCommand;
import com.reprumo.backend.exercise.ExerciseService;
import com.reprumo.backend.exercise.LoadConvention;
import com.reprumo.backend.user.CreateUserRequest;
import com.reprumo.backend.user.UserService;
import com.reprumo.backend.workout.WorkoutRequests.CreateRoutine;
import com.reprumo.backend.workout.WorkoutRequests.SavePlan;

@SpringBootTest
@ActiveProfiles("test")
@TestPropertySource(locations = "classpath:application-test.properties")
class WorkoutConcurrencyTests {

	@Autowired
	private WorkoutService service;

	@Autowired
	private ExerciseService exercises;

	@Autowired
	private UserService users;

	@Autowired
	private JdbcTemplate jdbc;

	private UUID owner;

	@Test
	void allowsOnlyOneConcurrentSessionForTheSameRoutine() throws Exception {
		owner = users.create(new CreateUserRequest("Concurrent owner", UUID.randomUUID() + "@example.com",
				"a long password for tests")).id();
		UUID exerciseId = exercises.create(owner, new CreateExerciseCommand("Exercise", null, LoadConvention.MACHINE_DISPLAY)).id();
		UUID routineId = service.create(owner, new CreateRoutine(null)).id();
		service.add(owner, routineId, new SavePlan(exerciseId, 1, 6, 10, BigDecimal.TEN, null));
		CountDownLatch ready = new CountDownLatch(2);
		CountDownLatch start = new CountDownLatch(1);
		Callable<Boolean> attempt = () -> {
			ready.countDown();
			if (!start.await(10, TimeUnit.SECONDS)) {
				throw new IllegalStateException("Concurrent test did not start in time.");
			}
			try {
				service.start(owner, routineId);
				return true;
			}
			catch (DomainException exception) {
				if (exception.status() != HttpStatus.CONFLICT) {
					throw exception;
				}
				return false;
			}
		};
		try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
			var first = executor.submit(attempt);
			var second = executor.submit(attempt);
			try {
				assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
			}
			finally {
				start.countDown();
			}
			assertThat(first.get(20, TimeUnit.SECONDS)).isNotEqualTo(second.get(20, TimeUnit.SECONDS));
		}
		assertThat(service.sessions(owner, routineId)).hasSize(1);
	}

	@AfterEach
	void removeOnlyThisTestsCommittedData() {
		if (owner != null) {
			jdbc.update("""
					DELETE FROM reprumo.session_set WHERE session_exercise_id IN
					(SELECT e.id FROM reprumo.session_exercise e JOIN reprumo.workout_session s ON s.id = e.session_id
					JOIN reprumo.workout_routine r ON r.id = s.routine_id WHERE r.user_id = ?)
					""", owner);
			jdbc.update("""
					DELETE FROM reprumo.session_exercise WHERE session_id IN
					(SELECT s.id FROM reprumo.workout_session s JOIN reprumo.workout_routine r ON r.id = s.routine_id WHERE r.user_id = ?)
					""", owner);
			jdbc.update("DELETE FROM reprumo.workout_session WHERE routine_id IN (SELECT id FROM reprumo.workout_routine WHERE user_id = ?)", owner);
			jdbc.update("DELETE FROM reprumo.routine_exercise WHERE routine_id IN (SELECT id FROM reprumo.workout_routine WHERE user_id = ?)", owner);
			jdbc.update("DELETE FROM reprumo.workout_routine WHERE user_id = ?", owner);
			jdbc.update("DELETE FROM reprumo.exercise WHERE user_id = ?", owner);
			jdbc.update("DELETE FROM reprumo.app_user WHERE id = ?", owner);
		}
	}
}
