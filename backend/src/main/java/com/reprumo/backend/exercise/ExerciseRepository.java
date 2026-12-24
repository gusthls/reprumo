package com.reprumo.backend.exercise;

import java.sql.Timestamp;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class ExerciseRepository {

	private final JdbcTemplate jdbc;

	public ExerciseRepository(JdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	void insert(Exercise exercise) {
		jdbc.update("""
				INSERT INTO reprumo.exercise
				    (id, name, description, load_convention, load_unit, created_at, updated_at)
				VALUES (?, ?, ?, ?, ?, ?, ?)
				""", exercise.id(), exercise.name(), exercise.description(), exercise.loadConvention().name(),
				exercise.loadUnit().name(), Timestamp.from(exercise.createdAt()), Timestamp.from(exercise.updatedAt()));
	}

	public Optional<Exercise> findById(UUID id) {
		Objects.requireNonNull(id, "Exercise id is required.");
		return jdbc.query("""
				SELECT id, name, description, load_convention, load_unit, created_at, updated_at
				FROM reprumo.exercise WHERE id = ?
				""", (rs, row) -> new Exercise(
				rs.getObject("id", UUID.class),
				rs.getString("name"),
				rs.getString("description"),
				LoadConvention.valueOf(rs.getString("load_convention")),
				LoadUnit.valueOf(rs.getString("load_unit")),
				rs.getTimestamp("created_at").toInstant(),
				rs.getTimestamp("updated_at").toInstant()), id).stream().findFirst();
	}
}
