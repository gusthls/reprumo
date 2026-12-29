package com.reprumo.backend.workout;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.annotation.Transactional;

import com.reprumo.backend.exercise.CreateExerciseCommand;
import com.reprumo.backend.exercise.ExerciseService;
import com.reprumo.backend.exercise.IncrementRule;
import com.reprumo.backend.exercise.LoadConvention;
import com.reprumo.backend.exercise.LoadUnit;
import com.reprumo.backend.user.CreateUserRequest;
import com.reprumo.backend.user.UserService;
import com.reprumo.backend.workout.WorkoutRequests.ConfirmLoad;
import com.reprumo.backend.workout.WorkoutRequests.CreateRoutine;
import com.reprumo.backend.workout.WorkoutRequests.SavePlan;
import com.reprumo.backend.workout.WorkoutRequests.SaveSet;

@SpringBootTest
@ActiveProfiles("test")
@TestPropertySource(locations = "classpath:application-test.properties")
@Transactional
@EnabledIfEnvironmentVariable(named = "REPRUMO_POSTGRES_TEST", matches = "true")
class WorkoutPostgresTests {

	@Autowired
	private WorkoutService service;

	@Autowired
	private ExerciseService exercises;

	@Autowired
	private UserService users;

	@Autowired
	private JdbcTemplate jdbc;

	@DynamicPropertySource
	static void postgresProperties(DynamicPropertyRegistry registry) {
		registry.add("spring.datasource.url", () -> required("SPRING_DATASOURCE_URL"));
		registry.add("spring.datasource.username", () -> required("SPRING_DATASOURCE_USERNAME"));
		registry.add("spring.datasource.password", () -> required("SPRING_DATASOURCE_PASSWORD"));
	}

	@Test
	void persistsSnapshotsResultsAndConfirmedProgressionOnPostgres() {
		assertThat(jdbc.queryForObject("SELECT version()", String.class)).startsWith("PostgreSQL");
		UUID owner = users.create(new CreateUserRequest("Postgres owner", UUID.randomUUID() + "@example.com",
				"a long password for tests")).id();
		UUID exerciseId = exercises.create(owner, new CreateExerciseCommand("Machine", null, LoadConvention.MACHINE_DISPLAY,
				LoadUnit.PLATES, new IncrementRule(IncrementRule.Type.FIXED, BigDecimal.ONE, null))).id();
		UUID routineId = service.create(owner, new CreateRoutine(null)).id();
		service.add(owner, routineId, new SavePlan(exerciseId, 1, 6, 10, BigDecimal.TEN, List.of(10)));
		var session = service.start(owner, routineId);
		service.saveSet(owner, session.id(), session.exercises().getFirst().id(), 1, new SaveSet(true, null, null));
		service.finish(owner, session.id());
		var progression = service.progressions(owner, routineId).getFirst();
		service.confirm(owner, progression.id(), new ConfirmLoad(null));
		assertThat(service.get(owner, routineId).exercises().getFirst().plannedLoad()).isEqualByComparingTo("11");
		assertThat(service.get(owner, routineId).exercises().getFirst().plannedReps()).containsExactly(6);
		assertThat(service.session(owner, session.id()).exercises().getFirst().sets().getFirst().actualLoad()).isEqualByComparingTo("10");
	}

	private static String required(String name) {
		return Objects.requireNonNull(System.getenv(name), name + " is required for PostgreSQL integration tests.");
	}
}
