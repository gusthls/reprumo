package com.reprumo.backend.workout;

import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.reprumo.backend.workout.WorkoutModels.Progression;
import com.reprumo.backend.workout.WorkoutModels.Routine;
import com.reprumo.backend.workout.WorkoutModels.Session;
import com.reprumo.backend.workout.WorkoutModels.SessionSummary;
import com.reprumo.backend.workout.WorkoutRequests.ConfirmLoad;
import com.reprumo.backend.workout.WorkoutRequests.CreateRoutine;
import com.reprumo.backend.workout.WorkoutRequests.RenameRoutine;
import com.reprumo.backend.workout.WorkoutRequests.Reorder;
import com.reprumo.backend.workout.WorkoutRequests.SavePlan;
import com.reprumo.backend.workout.WorkoutRequests.SaveSet;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping("/api")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Workouts", description = "Private routines, session snapshots and confirmed load progression.")
public class WorkoutController {

	private final WorkoutService service;

	public WorkoutController(WorkoutService service) {
		this.service = service;
	}

	@PostMapping("/routines")
	public ResponseEntity<Routine> create(JwtAuthenticationToken auth, @Valid @RequestBody CreateRoutine request) {
		return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore()).body(service.create(user(auth), request));
	}

	@GetMapping("/routines")
	public ResponseEntity<List<Routine>> list(JwtAuthenticationToken auth,
			@RequestParam(required = false) UUID parentId) {
		return ok(service.list(user(auth), parentId));
	}

	@GetMapping("/routines/{routineId}")
	public ResponseEntity<Routine> get(JwtAuthenticationToken auth, @PathVariable UUID routineId) {
		return ok(service.get(user(auth), routineId));
	}

	@PutMapping("/routines/{routineId}")
	public ResponseEntity<Routine> rename(JwtAuthenticationToken auth, @PathVariable UUID routineId,
			@Valid @RequestBody RenameRoutine request) {
		return ok(service.rename(user(auth), routineId, request));
	}

	@PostMapping("/routines/{routineId}/exercises")
	public ResponseEntity<Routine> add(JwtAuthenticationToken auth, @PathVariable UUID routineId,
			@Valid @RequestBody SavePlan request) {
		return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore())
				.body(service.add(user(auth), routineId, request));
	}

	@PutMapping("/routines/{routineId}/exercises/{planId}")
	public ResponseEntity<Routine> update(JwtAuthenticationToken auth, @PathVariable UUID routineId,
			@PathVariable UUID planId, @Valid @RequestBody SavePlan request) {
		return ok(service.update(user(auth), routineId, planId, request));
	}

	@DeleteMapping("/routines/{routineId}/exercises/{planId}")
	public ResponseEntity<Routine> remove(JwtAuthenticationToken auth, @PathVariable UUID routineId, @PathVariable UUID planId) {
		return ok(service.remove(user(auth), routineId, planId));
	}

	@PutMapping("/routines/{routineId}/order")
	public ResponseEntity<Routine> reorder(JwtAuthenticationToken auth, @PathVariable UUID routineId,
			@Valid @RequestBody Reorder request) {
		return ok(service.reorder(user(auth), routineId, request));
	}

	@PostMapping("/routines/{routineId}/sessions")
	public ResponseEntity<Session> start(JwtAuthenticationToken auth, @PathVariable UUID routineId) {
		return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore())
				.body(service.start(user(auth), routineId));
	}

	@GetMapping("/routines/{routineId}/sessions")
	public ResponseEntity<List<SessionSummary>> sessions(JwtAuthenticationToken auth, @PathVariable UUID routineId) {
		return ok(service.sessions(user(auth), routineId));
	}

	@GetMapping("/sessions/{sessionId}")
	public ResponseEntity<Session> session(JwtAuthenticationToken auth, @PathVariable UUID sessionId) {
		return ok(service.session(user(auth), sessionId));
	}

	@PutMapping("/sessions/{sessionId}/exercises/{sessionExerciseId}/sets/{number}")
	public ResponseEntity<Session> saveSet(JwtAuthenticationToken auth, @PathVariable UUID sessionId,
			@PathVariable UUID sessionExerciseId, @PathVariable int number, @Valid @RequestBody SaveSet request) {
		return ok(service.saveSet(user(auth), sessionId, sessionExerciseId, number, request));
	}

	@PostMapping("/sessions/{sessionId}/finish")
	public ResponseEntity<Session> finish(JwtAuthenticationToken auth, @PathVariable UUID sessionId) {
		return ok(service.finish(user(auth), sessionId));
	}

	@PostMapping("/sessions/{sessionId}/cancel")
	public ResponseEntity<Session> cancel(JwtAuthenticationToken auth, @PathVariable UUID sessionId) {
		return ok(service.cancel(user(auth), sessionId));
	}

	@GetMapping("/routines/{routineId}/progressions")
	public ResponseEntity<List<Progression>> progressions(JwtAuthenticationToken auth, @PathVariable UUID routineId) {
		return ok(service.progressions(user(auth), routineId));
	}

	@PostMapping("/progressions/{progressionId}/confirm")
	public ResponseEntity<Progression> confirm(JwtAuthenticationToken auth, @PathVariable UUID progressionId,
			@Valid @RequestBody ConfirmLoad request) {
		return ok(service.confirm(user(auth), progressionId, request));
	}

	private UUID user(JwtAuthenticationToken auth) {
		return UUID.fromString(auth.getName());
	}

	private <T> ResponseEntity<T> ok(T body) {
		return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
	}
}
