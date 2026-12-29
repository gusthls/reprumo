package com.reprumo.backend.workout;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import com.reprumo.backend.api.DomainException;
import com.reprumo.backend.exercise.IncrementRule;
import com.reprumo.backend.exercise.LoadConvention;
import com.reprumo.backend.exercise.LoadUnit;
import com.reprumo.backend.workout.WorkoutModels.Plan;
import com.reprumo.backend.workout.WorkoutModels.Progression;
import com.reprumo.backend.workout.WorkoutModels.ProgressionStatus;
import com.reprumo.backend.workout.WorkoutModels.Routine;
import com.reprumo.backend.workout.WorkoutModels.Session;
import com.reprumo.backend.workout.WorkoutModels.SessionExercise;
import com.reprumo.backend.workout.WorkoutModels.SessionStatus;
import com.reprumo.backend.workout.WorkoutModels.SessionSummary;
import com.reprumo.backend.workout.WorkoutModels.SetResult;

import tools.jackson.databind.ObjectMapper;

@Repository
public class WorkoutRepository {

	private final JdbcTemplate jdbc;
	private final ObjectMapper mapper;

	public WorkoutRepository(JdbcTemplate jdbc, ObjectMapper mapper) {
		this.jdbc = jdbc;
		this.mapper = mapper;
	}

	void lockUser(UUID userId) {
		if (jdbc.query("SELECT id FROM reprumo.app_user WHERE id = ? FOR UPDATE",
				(rs, row) -> rs.getObject("id", UUID.class), userId).isEmpty()) {
			throw DomainException.notFound();
		}
	}

	void lockRoutine(UUID userId, UUID routineId) {
		if (jdbc.query("SELECT id FROM reprumo.workout_routine WHERE user_id = ? AND id = ? FOR UPDATE",
				(rs, row) -> rs.getObject("id", UUID.class), userId, routineId).isEmpty()) {
			throw DomainException.notFound();
		}
	}

	int routineCount(UUID userId, UUID parentId) {
		return jdbc.queryForObject("""
				SELECT COUNT(*) FROM reprumo.workout_routine
				WHERE user_id = ? AND (parent_id = ? OR (parent_id IS NULL AND CAST(? AS UUID) IS NULL))
				""", Integer.class, userId, parentId, parentId);
	}

	void insertRoutine(UUID userId, UUID id, String name, Instant now, UUID parentId) {
		jdbc.update("""
				INSERT INTO reprumo.workout_routine (id, user_id, name, created_at, updated_at, parent_id)
				VALUES (?, ?, ?, ?, ?, ?)
				""", id, userId, name, Timestamp.from(now), Timestamp.from(now), parentId);
	}

	void rename(UUID routineId, String name, Instant now) {
		jdbc.update("UPDATE reprumo.workout_routine SET name = ?, updated_at = ? WHERE id = ?",
				name, Timestamp.from(now), routineId);
	}

	void touch(UUID routineId, Instant now) {
		jdbc.update("UPDATE reprumo.workout_routine SET updated_at = ? WHERE id = ?", Timestamp.from(now), routineId);
	}

	List<Routine> routines(UUID userId, UUID parentId) {
		return jdbc.query("""
				SELECT * FROM reprumo.workout_routine
				WHERE user_id = ? AND (parent_id = ? OR (parent_id IS NULL AND CAST(? AS UUID) IS NULL))
				ORDER BY created_at, id
				""", (rs, row) -> routine(rs), userId, parentId, parentId);
	}

	Optional<Routine> routine(UUID userId, UUID id) {
		return jdbc.query("SELECT * FROM reprumo.workout_routine WHERE user_id = ? AND id = ?",
				(rs, row) -> routine(rs), userId, id).stream().findFirst();
	}

	private Routine routine(ResultSet rs) throws SQLException {
		UUID id = rs.getObject("id", UUID.class);
		return new Routine(id, rs.getString("name"), instant(rs, "created_at"), instant(rs, "updated_at"),
				plans(id), rs.getObject("parent_id", UUID.class));
	}

	List<Plan> plans(UUID routineId) {
		return jdbc.query("""
				SELECT p.*, e.name, e.load_unit, e.load_convention, e.increment_rule
				FROM reprumo.routine_exercise p JOIN reprumo.exercise e ON e.id = p.exercise_id
				WHERE p.routine_id = ? ORDER BY p.position, p.id
				""", (rs, row) -> new Plan(rs.getObject("id", UUID.class), rs.getObject("exercise_id", UUID.class),
				rs.getString("name"), rs.getInt("position"), LoadUnit.valueOf(rs.getString("load_unit")),
				LoadConvention.valueOf(rs.getString("load_convention")), rs.getInt("min_reps"), rs.getInt("max_reps"),
				rs.getBigDecimal("planned_load"),
				List.of(mapper.readValue(rs.getString("planned_reps"), Integer[].class)),
				mapper.readValue(rs.getString("increment_rule"), IncrementRule.class)), routineId);
	}

	void insertPlan(UUID routineId, Plan plan) {
		jdbc.update("""
				INSERT INTO reprumo.routine_exercise
				(id, routine_id, exercise_id, position, min_reps, max_reps, planned_load, planned_reps)
				VALUES (?, ?, ?, ?, ?, ?, ?, ?)
				""", plan.id(), routineId, plan.exerciseId(), plan.position(), plan.minReps(), plan.maxReps(),
				plan.plannedLoad(), mapper.writeValueAsString(plan.plannedReps()));
	}

	void updatePlan(Plan plan) {
		jdbc.update("""
				UPDATE reprumo.routine_exercise
				SET min_reps = ?, max_reps = ?, planned_load = ?, planned_reps = ? WHERE id = ?
				""", plan.minReps(), plan.maxReps(), plan.plannedLoad(), mapper.writeValueAsString(plan.plannedReps()), plan.id());
	}

	void updateTargets(UUID planId, BigDecimal load, List<Integer> reps) {
		jdbc.update("UPDATE reprumo.routine_exercise SET planned_load = ?, planned_reps = ? WHERE id = ?",
				load, mapper.writeValueAsString(reps), planId);
	}

	void removePlan(UUID planId) {
		jdbc.update("DELETE FROM reprumo.routine_exercise WHERE id = ?", planId);
	}

	void position(UUID planId, int position) {
		jdbc.update("UPDATE reprumo.routine_exercise SET position = ? WHERE id = ?", position, planId);
	}

	boolean activeSession(UUID routineId) {
		return jdbc.queryForObject("""
				SELECT COUNT(*) FROM reprumo.workout_session WHERE routine_id = ? AND status = 'IN_PROGRESS'
				""", Integer.class, routineId) > 0;
	}

	void supersede(UUID routineId) {
		jdbc.update("UPDATE reprumo.load_progression SET status = 'SUPERSEDED' WHERE routine_id = ? AND status = 'PENDING'",
				routineId);
	}

	void insertSession(Session session) {
		jdbc.update("""
				INSERT INTO reprumo.workout_session (id, routine_id, routine_name, status, started_at)
				VALUES (?, ?, ?, 'IN_PROGRESS', ?)
				""", session.id(), session.routineId(), session.routineName(), Timestamp.from(session.startedAt()));
		for (SessionExercise exercise : session.exercises()) {
			jdbc.update("""
					INSERT INTO reprumo.session_exercise
					(id, session_id, routine_exercise_id, exercise_id, name, position, load_unit, load_convention,
					 min_reps, max_reps, planned_load, increment_rule)
					VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
					""", exercise.id(), session.id(), exercise.routineExerciseId(), exercise.exerciseId(), exercise.name(),
					exercise.position(), exercise.loadUnit().name(), exercise.loadConvention().name(), exercise.minReps(),
					exercise.maxReps(), exercise.plannedLoad(), mapper.writeValueAsString(exercise.incrementRule()));
			for (SetResult set : exercise.sets()) {
				jdbc.update("""
						INSERT INTO reprumo.session_set (session_exercise_id, set_number, planned_reps) VALUES (?, ?, ?)
						""", exercise.id(), set.number(), set.plannedReps());
			}
		}
	}

	List<SessionSummary> sessions(UUID routineId) {
		return jdbc.query("SELECT * FROM reprumo.workout_session WHERE routine_id = ? ORDER BY started_at DESC, id",
				(rs, row) -> new SessionSummary(rs.getObject("id", UUID.class), routineId, rs.getString("routine_name"),
						SessionStatus.valueOf(rs.getString("status")), instant(rs, "started_at"), instant(rs, "finished_at")),
				routineId);
	}

	Optional<Session> session(UUID userId, UUID sessionId) {
		return jdbc.query("""
				SELECT s.* FROM reprumo.workout_session s
				JOIN reprumo.workout_routine r ON r.id = s.routine_id WHERE r.user_id = ? AND s.id = ?
				""", (rs, row) -> new Session(rs.getObject("id", UUID.class), rs.getObject("routine_id", UUID.class),
				rs.getString("routine_name"), SessionStatus.valueOf(rs.getString("status")), instant(rs, "started_at"),
				instant(rs, "finished_at"), sessionExercises(sessionId)), userId, sessionId).stream().findFirst();
	}

	private List<SessionExercise> sessionExercises(UUID sessionId) {
		return jdbc.query("SELECT * FROM reprumo.session_exercise WHERE session_id = ? ORDER BY position, id",
				(rs, row) -> {
					UUID id = rs.getObject("id", UUID.class);
					return new SessionExercise(id, rs.getObject("routine_exercise_id", UUID.class),
							rs.getObject("exercise_id", UUID.class), rs.getString("name"), rs.getInt("position"),
							LoadUnit.valueOf(rs.getString("load_unit")),
							LoadConvention.valueOf(rs.getString("load_convention")),
							rs.getInt("min_reps"), rs.getInt("max_reps"), rs.getBigDecimal("planned_load"),
							mapper.readValue(rs.getString("increment_rule"), IncrementRule.class), sets(id));
				}, sessionId);
	}

	private List<SetResult> sets(UUID sessionExerciseId) {
		return jdbc.query("SELECT * FROM reprumo.session_set WHERE session_exercise_id = ? ORDER BY set_number",
				(rs, row) -> new SetResult(rs.getInt("set_number"), rs.getInt("planned_reps"), rs.getBoolean("completed"),
						rs.getObject("actual_reps", Integer.class), rs.getBigDecimal("actual_load")), sessionExerciseId);
	}

	void saveSet(UUID exerciseId, SetResult set) {
		jdbc.update("""
				UPDATE reprumo.session_set SET completed = ?, actual_reps = ?, actual_load = ?
				WHERE session_exercise_id = ? AND set_number = ?
				""", set.completed(), set.actualReps(), set.actualLoad(), exerciseId, set.number());
	}

	void finish(UUID sessionId, SessionStatus status, Instant now) {
		jdbc.update("UPDATE reprumo.workout_session SET status = ?, finished_at = ? WHERE id = ?",
				status.name(), Timestamp.from(now), sessionId);
	}

	void insertProgression(Progression progression) {
		jdbc.update("""
				INSERT INTO reprumo.load_progression
				(id, routine_id, routine_exercise_id, session_exercise_id, status, previous_load, suggested_load, recommended_at)
				VALUES (?, ?, ?, ?, 'PENDING', ?, ?, ?)
				""", progression.id(), progression.routineId(), progression.routineExerciseId(),
				progression.sessionExerciseId(), progression.previousLoad(), progression.suggestedLoad(),
				Timestamp.from(progression.recommendedAt()));
	}

	List<Progression> progressions(UUID routineId) {
		return jdbc.query("SELECT * FROM reprumo.load_progression WHERE routine_id = ? ORDER BY recommended_at DESC, id",
				(rs, row) -> progression(rs), routineId);
	}

	Optional<Progression> progression(UUID userId, UUID id) {
		return jdbc.query("""
				SELECT p.* FROM reprumo.load_progression p
				JOIN reprumo.workout_routine r ON r.id = p.routine_id WHERE r.user_id = ? AND p.id = ?
				""", (rs, row) -> progression(rs), userId, id).stream().findFirst();
	}

	void confirm(UUID progressionId, BigDecimal load, boolean adjusted, Instant now) {
		jdbc.update("""
				UPDATE reprumo.load_progression SET status = 'CONFIRMED', confirmed_load = ?, user_adjusted = ?, confirmed_at = ?
				WHERE id = ?
				""", load, adjusted, Timestamp.from(now), progressionId);
	}

	private Progression progression(ResultSet rs) throws SQLException {
		return new Progression(rs.getObject("id", UUID.class), rs.getObject("routine_id", UUID.class),
				rs.getObject("routine_exercise_id", UUID.class), rs.getObject("session_exercise_id", UUID.class),
				ProgressionStatus.valueOf(rs.getString("status")), rs.getBigDecimal("previous_load"),
				rs.getBigDecimal("suggested_load"), rs.getBigDecimal("confirmed_load"), rs.getBoolean("user_adjusted"),
				instant(rs, "recommended_at"), instant(rs, "confirmed_at"));
	}

	private Instant instant(ResultSet rs, String column) throws SQLException {
		Timestamp value = rs.getTimestamp(column);
		return value == null ? null : value.toInstant();
	}
}
