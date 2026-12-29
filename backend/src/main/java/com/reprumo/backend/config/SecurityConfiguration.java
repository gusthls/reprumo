package com.reprumo.backend.config;

import java.util.Base64;
import java.util.UUID;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import com.nimbusds.jose.jwk.source.ImmutableSecret;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.web.SecurityFilterChain;

@Configuration(proxyBeanMethods = false)
public class SecurityConfiguration {

	@Bean
	SecretKey jwtSecretKey(@Value("${app.jwt.secret}") String encodedSecret) {
		byte[] secret;
		try {
			secret = Base64.getDecoder().decode(encodedSecret);
		}
		catch (IllegalArgumentException exception) {
			throw new IllegalArgumentException("REPRUMO_JWT_SECRET must be base64-encoded.", exception);
		}
		if (secret.length < 32) {
			throw new IllegalArgumentException("REPRUMO_JWT_SECRET must decode to at least 32 bytes.");
		}
		return new SecretKeySpec(secret, "HmacSHA256");
	}

	@Bean
	JwtEncoder jwtEncoder(SecretKey secret) {
		return new NimbusJwtEncoder(new ImmutableSecret<>(secret));
	}

	@Bean
	JwtDecoder jwtDecoder(SecretKey secret) {
		NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(secret).macAlgorithm(MacAlgorithm.HS256).build();
		OAuth2TokenValidator<Jwt> requiredClaims = jwt -> {
			if (jwt.getExpiresAt() == null || jwt.getSubject() == null) {
				return OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token"));
			}
			try {
				UUID.fromString(jwt.getSubject());
				return OAuth2TokenValidatorResult.success();
			}
			catch (IllegalArgumentException exception) {
				return OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token"));
			}
		};
		decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
				JwtValidators.createDefaultWithIssuer("reprumo"), requiredClaims));
		return decoder;
	}

	@Bean
	SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
		return http
				.csrf(csrf -> csrf.disable())
				.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
				.authorizeHttpRequests(auth -> auth
						.requestMatchers("/api/users", "/api/auth/login", "/api/health", "/api/health/**",
								"/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html", "/webjars/**",
								"/", "/index.html", "/error").permitAll()
						.anyRequest().authenticated())
				.oauth2ResourceServer(oauth -> oauth.jwt(Customizer.withDefaults()))
				.build();
	}
}
