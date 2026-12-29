package com.reprumo.backend.user;

import java.util.Locale;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import com.fasterxml.jackson.annotation.JsonProperty;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "User registration data. Unknown fields are rejected.",
		additionalProperties = Schema.AdditionalPropertiesValue.FALSE)
public record CreateUserRequest(
		@NotBlank @Size(max = 100)
		@Schema(requiredMode = Schema.RequiredMode.REQUIRED, minLength = 1, maxLength = 100,
				description = "Name with leading and trailing whitespace removed.", example = "Alex") String name,
		@NotBlank @Email @Size(max = 254)
		@Pattern(regexp = "^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")
		@Schema(requiredMode = Schema.RequiredMode.REQUIRED, format = "email", minLength = 3, maxLength = 254,
				description = "Unique e-mail address, trimmed and normalized to lowercase.",
				example = "alex@example.com") String email,
		@NotBlank @Size(min = 12, max = 128)
		@JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
		@Schema(requiredMode = Schema.RequiredMode.REQUIRED, format = "password", minLength = 12, maxLength = 128,
				accessMode = Schema.AccessMode.WRITE_ONLY,
				description = "Password of 12 to 128 characters. Never trimmed, returned or stored as plaintext.") String password) {

	public CreateUserRequest {
		name = name == null ? null : name.strip();
		email = email == null ? null : email.strip().toLowerCase(Locale.ROOT);
	}

	@Override
	public String toString() {
		return "CreateUserRequest[REDACTED]";
	}
}
