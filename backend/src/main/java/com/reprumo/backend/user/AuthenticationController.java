package com.reprumo.backend.user;

import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.reprumo.backend.api.ApiProblem;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping("/api/auth")
@Tag(name = "Authentication", description = "Login and current user.")
public class AuthenticationController {

	private final AuthenticationService authentication;
	private final UserRepository users;

	public AuthenticationController(AuthenticationService authentication, UserRepository users) {
		this.authentication = authentication;
		this.users = users;
	}

	@PostMapping(value = "/login", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
	@Operation(summary = "Exchange e-mail and password for a three-hour bearer token")
	public ResponseEntity<?> login(@Valid @RequestBody LoginRequest request) {
		return authentication.login(request)
				.<ResponseEntity<?>>map(token -> ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(token))
				.orElseGet(() -> ResponseEntity.status(HttpStatus.UNAUTHORIZED)
						.cacheControl(CacheControl.noStore()).contentType(MediaType.APPLICATION_PROBLEM_JSON)
						.body(new ApiProblem("urn:reprumo:problem:invalid-credentials", "Unauthorized", 401,
								"Invalid e-mail or password.", "/api/auth/login", List.of())));
	}

	@GetMapping(value = "/me", produces = MediaType.APPLICATION_JSON_VALUE)
	@Operation(summary = "Get the authenticated user", security = @SecurityRequirement(name = "bearerAuth"))
	public ResponseEntity<UserResponse> me(JwtAuthenticationToken authentication) {
		return users.findById(UUID.fromString(authentication.getToken().getSubject()))
				.map(user -> ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(UserResponse.from(user)))
				.orElseGet(() -> ResponseEntity.status(HttpStatus.UNAUTHORIZED).cacheControl(CacheControl.noStore()).build());
	}
}
