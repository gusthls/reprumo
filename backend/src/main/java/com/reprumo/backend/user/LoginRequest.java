package com.reprumo.backend.user;

import java.util.Locale;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import com.fasterxml.jackson.annotation.JsonProperty;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Credentials for an existing user.",
		additionalProperties = Schema.AdditionalPropertiesValue.FALSE)
public record LoginRequest(
		@NotBlank @Email @Size(max = 254) @Pattern(regexp = "^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")
		@Schema(requiredMode = Schema.RequiredMode.REQUIRED, format = "email") String email,
		@NotBlank @Size(max = 128)
		@JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
		@Schema(requiredMode = Schema.RequiredMode.REQUIRED, format = "password",
				accessMode = Schema.AccessMode.WRITE_ONLY) String password) {

	public LoginRequest {
		email = email == null ? null : email.strip().toLowerCase(Locale.ROOT);
	}

	@Override
	public String toString() {
		return "LoginRequest[REDACTED]";
	}
}
