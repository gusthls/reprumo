package com.reprumo.backend.workout;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

class WorkoutHierarchyMigrationTests {

	@Test
	void upgradesExistingProfilesWithoutLosingTheirExercisesAndEnforcesParentOwnership() {
		var dataSource = new DriverManagerDataSource(
				"jdbc:h2:mem:hierarchy-" + UUID.randomUUID() + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1", "sa", "");
		Flyway.configure().dataSource(dataSource).target("4").load().migrate();
		JdbcTemplate jdbc = new JdbcTemplate(dataSource);
		UUID owner = UUID.randomUUID();
		UUID other = UUID.randomUUID();
		UUID profile = UUID.randomUUID();
		UUID exercise = UUID.randomUUID();
		for (UUID id : new UUID[] {owner, other}) {
			jdbc.update("""
					INSERT INTO reprumo.app_user (id, name, email, password_hash, created_at)
					VALUES (?, 'Owner', ?, 'test-only-not-a-real-password-hash', CURRENT_TIMESTAMP)
					""", id, id + "@example.com");
		}
		jdbc.update("""
				INSERT INTO reprumo.workout_routine (id, user_id, name, created_at, updated_at)
				VALUES (?, ?, 'Impactus', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
				""", profile, owner);
		jdbc.update("""
				INSERT INTO reprumo.exercise
				(id, name, load_convention, load_unit, created_at, updated_at, user_id)
				VALUES (?, 'Supino', 'TOTAL_BARBELL', 'KG', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, ?)
				""", exercise, owner);
		jdbc.update("""
				INSERT INTO reprumo.routine_exercise
				(id, routine_id, exercise_id, position, min_reps, max_reps, planned_load, planned_reps)
				VALUES (?, ?, ?, 1, 6, 12, 20, '[11,10,9]')
				""", UUID.randomUUID(), profile, exercise);

		Flyway.configure().dataSource(dataSource).load().migrate();
		assertThat(jdbc.queryForObject("SELECT parent_id FROM reprumo.workout_routine WHERE id = ?",
				UUID.class, profile)).isNull();
		assertThat(jdbc.queryForObject("SELECT name FROM reprumo.workout_routine WHERE id = ?",
				String.class, profile)).isEqualTo("Impactus");
		assertThat(jdbc.queryForObject("SELECT planned_reps FROM reprumo.routine_exercise WHERE routine_id = ?",
				String.class, profile)).isEqualTo("[11,10,9]");
		assertThatThrownBy(() -> jdbc.update("""
				INSERT INTO reprumo.workout_routine (id, user_id, name, created_at, updated_at, parent_id)
				VALUES (?, ?, 'Foreign child', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, ?)
				""", UUID.randomUUID(), other, profile)).isInstanceOf(DataIntegrityViolationException.class);
	}
}
