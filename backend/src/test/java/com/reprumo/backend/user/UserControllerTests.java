package com.reprumo.backend.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"test", "dev"})
@TestPropertySource(locations = "classpath:application-test.properties")
@Transactional
class UserControllerTests {

	private static final String TEST_PASSWORD = "a long password for tests";

	@Autowired
	private MockMvc mvc;

	@Autowired
	private ObjectMapper mapper;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private UserRepository repository;

	@Autowired
	private PasswordEncoder passwords;

	@Test
	void createsUserAndStoresOnlyAVerifiablePasswordHash() throws Exception {
		String response = mvc.perform(post("/api/users")
						.contentType(MediaType.APPLICATION_JSON)
						.content(request("  Alex  ", "  ALEX@Example.com  ", TEST_PASSWORD)))
				.andExpect(status().isCreated())
				.andExpect(header().string("Cache-Control", "no-store"))
				.andExpect(jsonPath("$.name").value("Alex"))
				.andExpect(jsonPath("$.email").value("alex@example.com"))
				.andExpect(jsonPath("$.createdAt").isNotEmpty())
				.andExpect(jsonPath("$.password").doesNotExist())
				.andExpect(jsonPath("$.passwordHash").doesNotExist())
				.andExpect(jsonPath("$.accessToken").doesNotExist())
				.andReturn().getResponse().getContentAsString();

		UUID id = UUID.fromString(mapper.readTree(response).get("id").asString());
		assertThat(repository.findById(id)).isPresent();
		String hash = jdbc.queryForObject("SELECT password_hash FROM reprumo.app_user WHERE id = ?", String.class, id);
		assertThat(hash).isNotEqualTo(TEST_PASSWORD);
		assertThat(passwords.matches(TEST_PASSWORD, hash)).isTrue();
	}

	@Test
	void rejectsDuplicateEmailRegardlessOfCaseWithoutExposingDatabaseDetails() throws Exception {
		mvc.perform(post("/api/users").contentType(MediaType.APPLICATION_JSON)
						.content(request("Alex", "alex@example.com", TEST_PASSWORD)))
				.andExpect(status().isCreated());

		String response = mvc.perform(post("/api/users").contentType(MediaType.APPLICATION_JSON)
						.content(request("Another user", "ALEX@example.com", TEST_PASSWORD)))
				.andExpect(status().isConflict())
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
				.andExpect(jsonPath("$.type").value("urn:reprumo:problem:email-already-registered"))
				.andExpect(jsonPath("$.status").value(409))
				.andReturn().getResponse().getContentAsString();

		assertThat(response).doesNotContain(TEST_PASSWORD, "INSERT", "password_hash", "uq_app_user_email");
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM reprumo.app_user", Integer.class)).isEqualTo(1);
	}

	@ParameterizedTest
	@MethodSource("invalidRequests")
	void rejectsInvalidInputWithoutPersistingUser(String name, String email, String password) throws Exception {
		mvc.perform(post("/api/users").contentType(MediaType.APPLICATION_JSON)
						.content(request(name, email, password)))
				.andExpect(status().isBadRequest())
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.errors").isNotEmpty())
				.andExpect(jsonPath("$.password").doesNotExist());

		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM reprumo.app_user", Integer.class)).isZero();
	}

	@ParameterizedTest
	@ValueSource(strings = {"{", "{}",
			"""
			{"name":"Alex","email":"alex@example.com","password":"a long password for tests","role":"ADMIN"}
			"""})
	void rejectsMalformedMissingAndUnknownFields(String body) throws Exception {
		mvc.perform(post("/api/users").contentType(MediaType.APPLICATION_JSON).content(body))
				.andExpect(status().isBadRequest())
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
	}

	@Test
	void rejectsUnsupportedMediaTypesAndDoesNotExposeAUserList() throws Exception {
		mvc.perform(post("/api/users").contentType(MediaType.TEXT_PLAIN).content("not json"))
				.andExpect(status().isUnsupportedMediaType());
		mvc.perform(post("/api/users").contentType(MediaType.APPLICATION_JSON)
						.accept(MediaType.TEXT_HTML).content(request("Alex", "alex@example.com", TEST_PASSWORD)))
				.andExpect(status().isNotAcceptable());
		mvc.perform(get("/api/users")).andExpect(status().isMethodNotAllowed());
	}

	@Test
	void documentsThePublicRegistrationContractWithoutPasswordInTheResponse() throws Exception {
		mvc.perform(get("/v3/api-docs"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.paths['/api/users'].post.operationId").value("createUser"))
				.andExpect(jsonPath("$.paths['/api/users'].post.responses['201']").exists())
				.andExpect(jsonPath("$.paths['/api/users'].post.responses['400']").exists())
				.andExpect(jsonPath("$.paths['/api/users'].post.responses['409']").exists())
				.andExpect(jsonPath("$.paths['/api/users'].post.responses['415']").exists())
				.andExpect(jsonPath("$.paths['/api/users'].post.responses['500']").exists())
				.andExpect(jsonPath("$.paths['/api/users'].post.security").doesNotExist())
				.andExpect(jsonPath("$.components.schemas.CreateUserRequest.additionalProperties").value(false))
				.andExpect(jsonPath("$.components.schemas.CreateUserRequest.properties.email.format").value("email"))
				.andExpect(jsonPath("$.components.schemas.CreateUserRequest.properties.password.writeOnly").value(true))
				.andExpect(jsonPath("$.components.schemas.CreateUserRequest.properties.password.minLength").value(12))
				.andExpect(jsonPath("$.components.schemas.UserResponse.properties.password").doesNotExist())
				.andExpect(jsonPath("$.components.schemas.UserResponse.properties.passwordHash").doesNotExist());

		mvc.perform(get("/swagger-ui/index.html"))
				.andExpect(status().isOk())
				.andExpect(content().string(org.hamcrest.Matchers.containsString("Swagger UI")));
	}

	private String request(String name, String email, String password) {
		Map<String, String> fields = new HashMap<>();
		fields.put("name", name);
		fields.put("email", email);
		fields.put("password", password);
		return mapper.writeValueAsString(fields);
	}

	static Stream<Arguments> invalidRequests() {
		return Stream.of(
				Arguments.of("  ", "alex@example.com", TEST_PASSWORD),
				Arguments.of("x".repeat(101), "alex@example.com", TEST_PASSWORD),
				Arguments.of("Alex", "not-an-email", TEST_PASSWORD),
				Arguments.of("Alex", "x".repeat(250) + "@example.com", TEST_PASSWORD),
				Arguments.of("Alex", null, TEST_PASSWORD),
				Arguments.of("Alex", "alex@example.com", "too short"),
				Arguments.of("Alex", "alex@example.com", "x".repeat(129)),
				Arguments.of("Alex", "alex@example.com", null));
	}
}
