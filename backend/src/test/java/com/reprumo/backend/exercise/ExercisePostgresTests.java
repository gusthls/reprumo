package com.reprumo.backend.exercise;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Objects;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;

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

	@DynamicPropertySource
	static void postgresProperties(DynamicPropertyRegistry registry) {
		registry.add("spring.datasource.url", () -> requiredEnvironment("SPRING_DATASOURCE_URL"));
		registry.add("spring.datasource.username", () -> requiredEnvironment("SPRING_DATASOURCE_USERNAME"));
		registry.add("spring.datasource.password", () -> requiredEnvironment("SPRING_DATASOURCE_PASSWORD"));
	}

	@Test
	void migrationAndPersistenceWorkOnPostgresWithoutLeavingExerciseDataBehind() {
		assertThat(jdbc.queryForObject("SELECT version()", String.class)).startsWith("PostgreSQL");

		Exercise exercise = service.create(new CreateExerciseCommand(
				"Teste de persistencia PostgreSQL", null, LoadConvention.TOTAL_BARBELL));

		assertThat(repository.findById(exercise.id())).contains(exercise);
		assertThat(jdbc.queryForObject("""
				SELECT COUNT(*) FROM information_schema.tables
				WHERE table_schema = 'reprumo' AND table_name = 'exercise'
				""", Integer.class)).isEqualTo(1);
	}

	private static String requiredEnvironment(String name) {
		return Objects.requireNonNull(System.getenv(name), name + " must be set for PostgreSQL integration tests.");
	}
}
