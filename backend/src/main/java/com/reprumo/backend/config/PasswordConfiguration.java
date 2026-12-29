package com.reprumo.backend.config;

import java.util.Map;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.password.DelegatingPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.crypto.password.Pbkdf2PasswordEncoder;
import org.springframework.security.crypto.password.Pbkdf2PasswordEncoder.SecretKeyFactoryAlgorithm;

@Configuration(proxyBeanMethods = false)
public class PasswordConfiguration {

	@Bean
	PasswordEncoder passwordEncoder() {
		Pbkdf2PasswordEncoder encoder = new Pbkdf2PasswordEncoder(
				"", 16, 600_000, SecretKeyFactoryAlgorithm.PBKDF2WithHmacSHA256);
		encoder.setEncodeHashAsBase64(true);
		return new DelegatingPasswordEncoder("pbkdf2-sha256-600000", Map.of("pbkdf2-sha256-600000", encoder));
	}
}
