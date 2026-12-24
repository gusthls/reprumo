package com.reprumo.backend.user;

import jakarta.validation.Valid;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.reprumo.backend.api.ApiProblem;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping("/api/users")
@Tag(name = "Users", description = "User registration. Login and access tokens are outside this API's current scope.")
public class UserController {

	private final UserService service;

	public UserController(UserService service) {
		this.service = service;
	}

	@PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
	@Operation(operationId = "createUser", summary = "Create a user",
			description = "Registers a user with a unique, case-insensitive e-mail and a securely hashed password. "
					+ "This public operation does not log the user in or issue an access token.")
	@ApiResponse(responseCode = "201", description = "User created. No password data or access token is returned.",
			content = @Content(mediaType = "application/json", schema = @Schema(implementation = UserResponse.class),
					examples = @ExampleObject(value = """
							{"id":"69e1ec5c-94c9-46d6-95f5-a8124d102aef","name":"Alex",
							"email":"alex@example.com","createdAt":"2026-12-24T17:00:00Z"}
							""")))
	@ApiResponse(responseCode = "400", description = "Invalid JSON, unknown fields or invalid field values.",
			content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ApiProblem.class)))
	@ApiResponse(responseCode = "405", description = "HTTP method is not supported.",
			content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ApiProblem.class)))
	@ApiResponse(responseCode = "406", description = "The Accept header must allow application/json.",
			content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ApiProblem.class)))
	@ApiResponse(responseCode = "409", description = "The e-mail address is already registered.",
			content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ApiProblem.class)))
	@ApiResponse(responseCode = "415", description = "The Content-Type header must be application/json.",
			content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ApiProblem.class)))
	@ApiResponse(responseCode = "500", description = "Unexpected server error without internal implementation details.",
			content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ApiProblem.class)))
	public ResponseEntity<UserResponse> create(@Valid @RequestBody CreateUserRequest request) {
		UserResponse user = UserResponse.from(service.create(request));
		return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore()).body(user);
	}
}
