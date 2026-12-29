package com.reprumo.backend.config;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class SecurityConfigurationTests {

	private final SecurityConfiguration configuration = new SecurityConfiguration();

	@Test
	void rejectsMalformedOrShortSigningKeys() {
		assertThatThrownBy(() -> configuration.jwtSecretKey("not base64!"))
				.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> configuration.jwtSecretKey("c2hvcnQ="))
				.isInstanceOf(IllegalArgumentException.class);
	}
}
