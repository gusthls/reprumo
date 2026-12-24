package com.reprumo.backend.user;

import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

@Service
@Validated
public class UserService {

	private final UserRepository repository;
	private final PasswordEncoder passwords;
	private final Clock clock;

	public UserService(UserRepository repository, PasswordEncoder passwords, Clock clock) {
		this.repository = repository;
		this.passwords = passwords;
		this.clock = clock;
	}

	@Transactional
	public User create(@NotNull @Valid CreateUserRequest request) {
		User user = new User(UUID.randomUUID(), request.name(), request.email(),
				clock.instant().truncatedTo(ChronoUnit.MICROS));
		String passwordHash = passwords.encode(request.password());
		try {
			repository.insert(user, passwordHash);
		}
		catch (DuplicateKeyException exception) {
			throw new EmailAlreadyRegisteredException();
		}
		return user;
	}
}
