package com.reprumo.backend.user;

import java.sql.Timestamp;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class UserRepository {

	private final JdbcTemplate jdbc;

	public UserRepository(JdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	void insert(User user, String passwordHash) {
		jdbc.update("""
				INSERT INTO reprumo.app_user (id, name, email, password_hash, created_at)
				VALUES (?, ?, ?, ?, ?)
				""", user.id(), user.name(), user.email(), passwordHash, Timestamp.from(user.createdAt()));
	}

	public Optional<User> findById(UUID id) {
		Objects.requireNonNull(id, "User id is required.");
		return jdbc.query("""
				SELECT id, name, email, created_at FROM reprumo.app_user WHERE id = ?
				""", (rs, row) -> new User(rs.getObject("id", UUID.class), rs.getString("name"),
				rs.getString("email"), rs.getTimestamp("created_at").toInstant()), id).stream().findFirst();
	}

	Optional<Credentials> findCredentialsByEmail(String email) {
		return jdbc.query("""
				SELECT id, password_hash FROM reprumo.app_user WHERE email = ?
				""", (rs, row) -> new Credentials(rs.getObject("id", UUID.class),
				rs.getString("password_hash")), email).stream().findFirst();
	}

	record Credentials(UUID userId, String passwordHash) {
		@Override
		public String toString() {
			return "Credentials[REDACTED]";
		}
	}
}
