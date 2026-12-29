package com.reprumo.backend.exercise;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.stream.Stream;
import java.util.UUID;

import jakarta.validation.ConstraintViolationException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.annotation.Transactional;
import com.reprumo.backend.user.UserService;
import com.reprumo.backend.user.CreateUserRequest;

@SpringBootTest
@ActiveProfiles("test")
@TestPropertySource(locations = "classpath:application-test.properties")
@Transactional
class ExerciseServiceTests {

	@Autowired
	private ExerciseService service;

	@Autowired
	private ExerciseRepository repository;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private UserService users;

	private UUID userId;

	@BeforeEach
	void createOwner() {
		userId = users.create(new CreateUserRequest("Exercise owner", UUID.randomUUID() + "@example.com",
				"a long password for tests")).id();
	}

	@Test
	void createsExerciseWithNormalizedTextAndConsistentLoadConvention() {
		Exercise exercise = service.create(userId, new CreateExerciseCommand(
				"  Supino com halteres  ", "  Registrar a carga de cada halter.  ", LoadConvention.PER_DUMBBELL));

		assertThat(exercise.name()).isEqualTo("Supino com halteres");
		assertThat(exercise.description()).isEqualTo("Registrar a carga de cada halter.");
		assertThat(exercise.loadUnit()).isEqualTo(LoadUnit.KG);
		assertThat(exercise.createdAt()).isEqualTo(exercise.updatedAt());
		assertThat(repository.findById(userId, exercise.id())).contains(exercise);
	}

	@Test
	void allowsExerciseWithoutDescription() {
		Exercise exercise = service.create(userId, new CreateExerciseCommand("Puxada", "  ", LoadConvention.MACHINE_DISPLAY));

		assertThat(repository.findById(userId, exercise.id())).contains(exercise);
		assertThat(exercise.description()).isNull();
	}

	@ParameterizedTest
	@MethodSource("invalidCommands")
	void rejectsInvalidInputWithoutPersistingAnExercise(CreateExerciseCommand command) {
		Integer before = jdbc.queryForObject("SELECT COUNT(*) FROM reprumo.exercise", Integer.class);

		assertThatThrownBy(() -> service.create(userId, command)).isInstanceOf(ConstraintViolationException.class);

		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM reprumo.exercise", Integer.class)).isEqualTo(before);
	}

	@Test
	void databaseRejectsUnsupportedLoadUnitsEvenWhenBypassingTheService() {
		Exercise exercise = service.create(userId, new CreateExerciseCommand("Agachamento", null, LoadConvention.TOTAL_BARBELL));

		assertThatThrownBy(() -> jdbc.update("UPDATE reprumo.exercise SET load_unit = ? WHERE id = ?",
				"LB", exercise.id())).isInstanceOf(DataIntegrityViolationException.class);
	}

	static Stream<CreateExerciseCommand> invalidCommands() {
		return Stream.of(
				null,
				new CreateExerciseCommand(null, null, LoadConvention.PER_DUMBBELL),
				new CreateExerciseCommand("  ", null, LoadConvention.PER_DUMBBELL),
				new CreateExerciseCommand("x".repeat(121), null, LoadConvention.PER_DUMBBELL),
				new CreateExerciseCommand("Supino", "x".repeat(1001), LoadConvention.TOTAL_BARBELL),
				new CreateExerciseCommand("Supino", null, null));
	}
}
