package com.reprumo.backend.user;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

@Service
public class AuthenticationService {

	private static final Duration TOKEN_LIFETIME = Duration.ofHours(3);

	private final UserRepository repository;
	private final PasswordEncoder passwords;
	private final JwtEncoder encoder;
	private final Clock clock;
	private final String dummyHash;

	public AuthenticationService(UserRepository repository, PasswordEncoder passwords, JwtEncoder encoder, Clock clock) {
		this.repository = repository;
		this.passwords = passwords;
		this.encoder = encoder;
		this.clock = clock;
		this.dummyHash = passwords.encode("not-a-real-user-password");
	}

	Optional<TokenResponse> login(LoginRequest request) {
		Optional<UserRepository.Credentials> credentials = repository.findCredentialsByEmail(request.email());
		boolean matches = passwords.matches(request.password(),
				credentials.map(UserRepository.Credentials::passwordHash).orElse(dummyHash));
		if (credentials.isEmpty() || !matches) {
			return Optional.empty();
		}
		Instant issuedAt = clock.instant();
		JwtClaimsSet claims = JwtClaimsSet.builder().issuer("reprumo")
				.subject(credentials.orElseThrow().userId().toString())
				.issuedAt(issuedAt).expiresAt(issuedAt.plus(TOKEN_LIFETIME)).build();
		String token = encoder.encode(JwtEncoderParameters.from(
				JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
		return Optional.of(new TokenResponse(token, "Bearer", TOKEN_LIFETIME.toSeconds()));
	}
}
