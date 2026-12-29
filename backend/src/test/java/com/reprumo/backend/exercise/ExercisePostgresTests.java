package com.reprumo.backend.exercise;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Objects;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;
import com.reprumo.backend.user.CreateUserRequest;
import com.reprumo.backend.user.UserService;

@SpringBootTest
@Transactional
@EnabledIfEnvironmentVariable(named = "REPRUMO_POSTGRES_TEST", matches = "true")
class ExercisePostgresTests {

	@Autowired
	private ExerciseService service;

	@Autowired
	private ExerciseRepository repository;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private UserService users;

	@DynamicPropertySource
	static void postgresProperties(DynamicPropertyRegistry registry) {
		registry.add("spring.datasource.url", () -> requiredEnvironment("SPRING_DATASOURCE_URL"));
		registry.add("spring.datasource.username", () -> requiredEnvironment("SPRING_DATASOURCE_USERNAME"));
		registry.add("spring.datasource.password", () -> requiredEnvironment("SPRING_DATASOURCE_PASSWORD"));
	}

	@Test
	void migrationAndPersistenceWorkOnPostgresWithoutLeavingExerciseDataBehind() {
		assertThat(jdbc.queryForObject("SELECT version()", String.class)).startsWith("PostgreSQL");

		UUID userId = users.create(new CreateUserRequest("Exercise owner", UUID.randomUUID() + "@example.com",
				"a long password for tests")).id();
		Exercise exercise = service.create(userId, new CreateExerciseCommand(
				"Teste de persistencia PostgreSQL", null, LoadConvention.TOTAL_BARBELL));

		assertThat(repository.findById(userId, exercise.id())).contains(exercise);
		assertThat(jdbc.queryForObject("""
				SELECT COUNT(*) FROM information_schema.tables
				WHERE table_schema = 'reprumo' AND table_name = 'exercise'
				""", Integer.class)).isEqualTo(1);
	}

	private static String requiredEnvironment(String name) {
		return Objects.requireNonNull(System.getenv(name), name + " must be set for PostgreSQL integration tests.");
	}
}
