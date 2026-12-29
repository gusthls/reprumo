package com.reprumo.backend.user;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Bearer access token; expires after the indicated number of seconds.")
public record TokenResponse(String accessToken, String tokenType, long expiresIn) {
	@Override
	public String toString() {
		return "TokenResponse[REDACTED]";
	}
}
