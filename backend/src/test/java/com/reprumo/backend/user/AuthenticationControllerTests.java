package com.reprumo.backend.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"test", "dev"})
@TestPropertySource(locations = "classpath:application-test.properties")
@Transactional
class AuthenticationControllerTests {

	private static final String PASSWORD = "a long password for tests";

	@Autowired
	private MockMvc mvc;

	@Autowired
	private ObjectMapper mapper;

	@Autowired
	private JwtDecoder decoder;

	@Autowired
	private JwtEncoder encoder;

	@Test
	void logsInWithNormalizedEmailAndUsesTokenForCurrentUser() throws Exception {
		createUser();
		String response = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
						.content(login("  ALEX@Example.com  ", PASSWORD)))
				.andExpect(status().isOk())
				.andExpect(header().string("Cache-Control", "no-store"))
				.andExpect(jsonPath("$.tokenType").value("Bearer"))
				.andExpect(jsonPath("$.expiresIn").value(10800))
				.andReturn().getResponse().getContentAsString();
		JsonNode body = mapper.readTree(response);
		String token = body.get("accessToken").asString();
		Jwt jwt = decoder.decode(token);
		assertThat(jwt.getExpiresAt()).isEqualTo(jwt.getIssuedAt().plusSeconds(10800));
		assertThat(jwt.getClaims()).doesNotContainKeys("email", "password", "passwordHash");

		mvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(header().string("Cache-Control", "no-store"))
				.andExpect(jsonPath("$.id").value(jwt.getSubject()))
				.andExpect(jsonPath("$.email").value("alex@example.com"))
				.andExpect(jsonPath("$.password").doesNotExist());
		int signatureStart = token.lastIndexOf('.') + 1;
		char replacement = token.charAt(signatureStart) == 'a' ? 'b' : 'a';
		assertRejected(token.substring(0, signatureStart) + replacement + token.substring(signatureStart + 1));

		mvc.perform(get("/v3/api-docs"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.paths['/api/auth/login'].post").exists())
				.andExpect(jsonPath("$.paths['/api/auth/me'].get.security[0].bearerAuth").isArray());
	}

	@Test
	void rejectsWrongPasswordAndUnknownUserWithSameResponse() throws Exception {
		createUser();
		String wrongPassword = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
						.content(login("alex@example.com", "wrong password")))
				.andExpect(status().isUnauthorized())
				.andExpect(header().string("Cache-Control", "no-store"))
				.andReturn().getResponse().getContentAsString();
		String unknownUser = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
						.content(login("missing@example.com", "wrong password")))
				.andExpect(status().isUnauthorized())
				.andReturn().getResponse().getContentAsString();
		assertThat(wrongPassword).isEqualTo(unknownUser).doesNotContain("wrong password", "alex@example.com");
	}

	@Test
	void rejectsInvalidInputAndUnauthenticatedRequests() throws Exception {
		mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
						.content("{\"email\":\"alex@example.com\",\"password\":\"secret\",\"role\":\"ADMIN\"}"))
				.andExpect(status().isBadRequest());
		mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
						.content(login("bad email", PASSWORD)))
				.andExpect(status().isBadRequest());
		mvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized());
		mvc.perform(get("/api/auth/me").header("Authorization", "Bearer invalid"))
				.andExpect(status().isUnauthorized());
		mvc.perform(get("/api/private")).andExpect(status().isUnauthorized());
	}

	@Test
	void rejectsExpiredWrongIssuerMissingExpirationAndUnknownUserTokens() throws Exception {
		Instant now = Instant.now();
		String userId = UUID.randomUUID().toString();
		assertRejected(signed(JwtClaimsSet.builder().issuer("reprumo").subject(userId)
				.issuedAt(now.minusSeconds(400)).expiresAt(now.minusSeconds(200)).build()));
		assertRejected(signed(JwtClaimsSet.builder().issuer("other").subject(userId)
				.issuedAt(now).expiresAt(now.plusSeconds(300)).build()));
		assertRejected(signed(JwtClaimsSet.builder().issuer("reprumo").subject(userId).issuedAt(now).build()));
		assertRejected(signed(JwtClaimsSet.builder().issuer("reprumo").subject("not-a-uuid")
				.issuedAt(now).expiresAt(now.plusSeconds(300)).build()));
		assertRejected(signed(JwtClaimsSet.builder().issuer("reprumo").subject(userId)
				.issuedAt(now).expiresAt(now.plusSeconds(300)).build()));
	}

	private void assertRejected(String token) throws Exception {
		mvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + token))
				.andExpect(status().isUnauthorized());
	}

	private String signed(JwtClaimsSet claims) {
		return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
				.getTokenValue();
	}

	private void createUser() throws Exception {
		mvc.perform(post("/api/users").contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"Alex\",\"email\":\"alex@example.com\",\"password\":\"" + PASSWORD + "\"}"))
				.andExpect(status().isCreated());
	}

	private String login(String email, String password) {
		return mapper.writeValueAsString(Map.of("email", email, "password", password));
	}
}
