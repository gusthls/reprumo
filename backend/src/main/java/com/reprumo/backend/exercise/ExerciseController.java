package com.reprumo.backend.exercise;

import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping("/api/exercises")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Exercises")
public class ExerciseController {

	private final ExerciseService service;

	public ExerciseController(ExerciseService service) {
		this.service = service;
	}

	@PostMapping
	public ResponseEntity<Exercise> create(JwtAuthenticationToken auth, @Valid @RequestBody CreateExerciseCommand request) {
		return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore())
				.body(service.create(UUID.fromString(auth.getName()), request));
	}

	@GetMapping
	public ResponseEntity<List<Exercise>> list(JwtAuthenticationToken auth) {
		return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.list(UUID.fromString(auth.getName())));
	}

	@GetMapping("/{id}")
	public ResponseEntity<Exercise> get(JwtAuthenticationToken auth, @PathVariable UUID id) {
		return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.get(UUID.fromString(auth.getName()), id));
	}

	@PutMapping("/{id}")
	public ResponseEntity<Exercise> update(JwtAuthenticationToken auth, @PathVariable UUID id,
			@Valid @RequestBody CreateExerciseCommand request) {
		return ResponseEntity.ok().cacheControl(CacheControl.noStore())
				.body(service.update(UUID.fromString(auth.getName()), id, request));
	}
}
