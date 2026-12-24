package com.reprumo.backend.api;

import java.util.List;

import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "RFC 9457 error response without credentials or internal exception details.",
		additionalProperties = Schema.AdditionalPropertiesValue.FALSE)
public record ApiProblem(
		@Schema(requiredMode = Schema.RequiredMode.REQUIRED, format = "uri", maxLength = 200,
				example = "urn:reprumo:problem:invalid-request") String type,
		@Schema(requiredMode = Schema.RequiredMode.REQUIRED, maxLength = 100, example = "Bad Request") String title,
		@Schema(requiredMode = Schema.RequiredMode.REQUIRED, minimum = "400", maximum = "599", example = "400") int status,
		@Schema(requiredMode = Schema.RequiredMode.REQUIRED, maxLength = 500,
				example = "One or more request fields are invalid.") String detail,
		@Schema(requiredMode = Schema.RequiredMode.REQUIRED, format = "uri-reference", maxLength = 2048,
				example = "/api/users") String instance,
		@ArraySchema(arraySchema = @Schema(requiredMode = Schema.RequiredMode.REQUIRED),
				maxItems = 20, schema = @Schema(implementation = FieldViolation.class))
		List<FieldViolation> errors) {

	@Schema(additionalProperties = Schema.AdditionalPropertiesValue.FALSE)
	public record FieldViolation(
			@Schema(requiredMode = Schema.RequiredMode.REQUIRED, maxLength = 100, example = "email") String field,
			@Schema(requiredMode = Schema.RequiredMode.REQUIRED, maxLength = 200,
					example = "must be a well-formed email address") String message) {
	}
}
