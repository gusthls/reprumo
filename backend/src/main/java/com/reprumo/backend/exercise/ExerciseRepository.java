package com.reprumo.backend.exercise;

import java.sql.Timestamp;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.ObjectMapper;

@Repository
public class ExerciseRepository {

	private final JdbcTemplate jdbc;
	private final ObjectMapper mapper;

	public ExerciseRepository(JdbcTemplate jdbc, ObjectMapper mapper) {
		this.jdbc = jdbc;
		this.mapper = mapper;
	}

	void insert(UUID userId, Exercise exercise) {
		jdbc.update("""
				INSERT INTO reprumo.exercise
				    (id, user_id, name, description, load_convention, load_unit, increment_rule, created_at, updated_at)
				VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
				""", exercise.id(), userId, exercise.name(), exercise.description(), exercise.loadConvention().name(),
				exercise.loadUnit().name(), mapper.writeValueAsString(exercise.incrementRule()),
				Timestamp.from(exercise.createdAt()), Timestamp.from(exercise.updatedAt()));
	}

	public Optional<Exercise> findById(UUID userId, UUID id) {
		Objects.requireNonNull(id, "Exercise id is required.");
		return jdbc.query("""
				SELECT * FROM reprumo.exercise WHERE user_id = ? AND id = ?
				""", (rs, row) -> map(rs), userId, id).stream().findFirst();
	}

	List<Exercise> list(UUID userId) {
		return jdbc.query("SELECT * FROM reprumo.exercise WHERE user_id = ? ORDER BY created_at, id",
				(rs, row) -> map(rs), userId);
	}

	void update(UUID userId, Exercise exercise) {
		jdbc.update("""
				UPDATE reprumo.exercise SET name = ?, description = ?, increment_rule = ?, updated_at = ?
				WHERE user_id = ? AND id = ?
				""", exercise.name(), exercise.description(), mapper.writeValueAsString(exercise.incrementRule()),
				Timestamp.from(exercise.updatedAt()), userId, exercise.id());
	}

	private Exercise map(ResultSet rs) throws SQLException {
		return new Exercise(
				rs.getObject("id", UUID.class),
				rs.getString("name"),
				rs.getString("description"),
				LoadConvention.valueOf(rs.getString("load_convention")),
				LoadUnit.valueOf(rs.getString("load_unit")),
				mapper.readValue(rs.getString("increment_rule"), IncrementRule.class),
				rs.getTimestamp("created_at").toInstant(),
				rs.getTimestamp("updated_at").toInstant());
	}
}
