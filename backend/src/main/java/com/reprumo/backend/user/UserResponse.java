package com.reprumo.backend.user;

import java.time.Instant;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Created user. Does not expose password data.",
		additionalProperties = Schema.AdditionalPropertiesValue.FALSE)
public record UserResponse(
		@Schema(requiredMode = Schema.RequiredMode.REQUIRED, format = "uuid", minLength = 36, maxLength = 36,
				example = "69e1ec5c-94c9-46d6-95f5-a8124d102aef") UUID id,
		@Schema(requiredMode = Schema.RequiredMode.REQUIRED, minLength = 1, maxLength = 100, example = "Alex") String name,
		@Schema(requiredMode = Schema.RequiredMode.REQUIRED, format = "email", minLength = 3, maxLength = 254,
				example = "alex@example.com") String email,
		@Schema(requiredMode = Schema.RequiredMode.REQUIRED, format = "date-time", maxLength = 35,
				example = "2026-12-24T17:00:00Z") Instant createdAt) {

	static UserResponse from(User user) {
		return new UserResponse(user.id(), user.name(), user.email(), user.createdAt());
	}
}
