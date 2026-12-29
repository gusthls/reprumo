package com.reprumo.backend.user;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Objects;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.transaction.AfterTransaction;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
@EnabledIfEnvironmentVariable(named = "REPRUMO_POSTGRES_TEST", matches = "true")
class UserPostgresTests {

	@Autowired
	private UserService service;

	@Autowired
	private UserRepository repository;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private PasswordEncoder passwords;

	private UUID createdId;

	@DynamicPropertySource
	static void postgresProperties(DynamicPropertyRegistry registry) {
		registry.add("spring.datasource.url", () -> requiredEnvironment("SPRING_DATASOURCE_URL"));
		registry.add("spring.datasource.username", () -> requiredEnvironment("SPRING_DATASOURCE_USERNAME"));
		registry.add("spring.datasource.password", () -> requiredEnvironment("SPRING_DATASOURCE_PASSWORD"));
	}

	@Test
	void persistsUserAndPasswordHashOnPostgres() {
		assertThat(jdbc.queryForObject("SELECT version()", String.class)).startsWith("PostgreSQL");
		String password = "a long integration test password";
		User user = service.create(new CreateUserRequest("Integration test",
				"integration-" + UUID.randomUUID() + "@example.invalid", password));
		createdId = user.id();

		assertThat(repository.findById(user.id())).contains(user);
		String hash = jdbc.queryForObject("SELECT password_hash FROM reprumo.app_user WHERE id = ?",
				String.class, user.id());
		assertThat(passwords.matches(password, hash)).isTrue();
	}

	@AfterTransaction
	void registrationWasRolledBack() {
		if (createdId != null) {
			assertThat(repository.findById(createdId)).isEmpty();
		}
	}

	private static String requiredEnvironment(String name) {
		return Objects.requireNonNull(System.getenv(name), name + " must be set for PostgreSQL integration tests.");
	}
}
