package com.reprumo.backend.workout;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import com.reprumo.backend.user.CreateUserRequest;
import com.reprumo.backend.user.UserService;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"test", "dev"})
@TestPropertySource(locations = "classpath:application-test.properties")
@Transactional
class WorkoutControllerTests {

	@Autowired
	private MockMvc mvc;

	@Autowired
	private ObjectMapper mapper;

	@Autowired
	private UserService users;

	@Autowired
	private JwtEncoder encoder;

	private String token;

	@BeforeEach
	void authenticateOwner() {
		token = newUserToken();
	}

	@Test
	void createsNestedProfilesAndStartsFromExistingPerSetTargetsWithoutInventingResults() throws Exception {
		JsonNode gym = call(post("/api/routines").content("{\"name\":\"Impactus\"}"), 201);
		String gymId = gym.get("id").asString();
		assertThat(gym.get("parentId").isNull()).isTrue();
		JsonNode push = call(post("/api/routines").content(json(Map.of("name", "Push", "parentId", gymId))), 201);
		String pushId = push.get("id").asString();
		assertThat(push.get("parentId").asString()).isEqualTo(gymId);
		JsonNode pull = call(post("/api/routines").content(json(Map.of("name", "Pull", "parentId", gymId))), 201);
		assertThat(pull.get("parentId").asString()).isEqualTo(gymId);
		JsonNode roots = call(get("/api/routines"), 200);
		assertThat(roots.size()).isEqualTo(1);
		assertThat(roots.get(0).get("id").asString()).isEqualTo(gymId);
		JsonNode children = call(get("/api/routines").param("parentId", gymId), 200);
		assertThat(children.size()).isEqualTo(2);
		assertThat(call(get("/api/routines").param("parentId", pushId), 200).size()).isZero();
		JsonNode unnamed = call(post("/api/routines").content(json(Map.of("parentId", gymId))), 201);
		assertThat(unnamed.get("name").asString()).isEqualTo("Treino 3");
		assertThat(unnamed.get("parentId").asString()).isEqualTo(gymId);

		String exerciseId = createExercise("KG").get("id").asString();
		JsonNode configured = call(post("/api/routines/" + pushId + "/exercises")
				.content(planBody(exerciseId, 3, 6, 12, List.of(11, 10, 9))), 201);
		assertThat(configured.get("exercises").get(0).get("plannedReps").toString()).isEqualTo("[11,10,9]");
		call(put("/api/routines/" + gymId).content("{\"name\":\"Impactus Centro\"}"), 200);
		assertThat(call(get("/api/routines/" + pushId), 200).get("parentId").asString()).isEqualTo(gymId);
		JsonNode session = call(post("/api/routines/" + pushId + "/sessions"), 201);
		JsonNode sets = session.get("exercises").get(0).get("sets");
		assertThat(sets.get(0).get("plannedReps").asInt()).isEqualTo(11);
		assertThat(sets.get(1).get("plannedReps").asInt()).isEqualTo(10);
		assertThat(sets.get(2).get("plannedReps").asInt()).isEqualTo(9);
		for (JsonNode set : sets) {
			assertThat(set.get("completed").asBoolean()).isFalse();
			assertThat(set.get("actualReps").isNull()).isTrue();
			assertThat(set.get("actualLoad").isNull()).isTrue();
		}
	}

	@Test
	void rejectsCreatingAWorkoutInsideAnotherWorkoutWithoutChangingExistingData() throws Exception {
		String gymId = call(post("/api/routines").content("{\"name\":\"Impactus\"}"), 201).get("id").asString();
		String pushId = call(post("/api/routines").content(json(Map.of("name", "Push", "parentId", gymId))), 201)
				.get("id").asString();
		call(post("/api/routines").content(json(Map.of("name", "Another workout", "parentId", pushId))), 400);
		call(post("/api/routines").content(json(Map.of("parentId", pushId))), 400);
		assertThat(call(get("/api/routines").param("parentId", pushId), 200).size()).isZero();
		assertThat(call(get("/api/routines").param("parentId", gymId), 200).size()).isEqualTo(1);
		assertThat(call(get("/api/routines/" + pushId), 200).get("parentId").asString()).isEqualTo(gymId);
	}

	@Test
	void rejectsForeignAndMissingParentsWithoutCreatingOrExposingChildren() throws Exception {
		String gymId = call(post("/api/routines").content("{\"name\":\"Impactus\"}"), 201).get("id").asString();
		token = newUserToken();
		call(post("/api/routines").content(json(Map.of("name", "Push", "parentId", gymId))), 404);
		call(get("/api/routines").param("parentId", gymId), 404);
		call(post("/api/routines").content(json(Map.of("parentId", UUID.randomUUID()))), 404);
		call(post("/api/routines").content("{\"parentId\":\"invalid-id\"}"), 400);
		assertThat(call(get("/api/routines"), 200).size()).isZero();
	}

	@Test
	void exposesTheCompleteWorkoutLifecycleAndOpenApi() throws Exception {
		String exerciseId = createExercise("KG").get("id").asString();
		call(get("/api/exercises"), 200);
		call(get("/api/exercises/" + exerciseId), 200);
		call(put("/api/exercises/" + exerciseId).content(exerciseBody("KG", "Renamed exercise")), 200);
		JsonNode routine = call(post("/api/routines").content("{}"), 201);
		String routineId = routine.get("id").asString();
		assertThat(routine.get("name").asString()).isEqualTo("Perfil 1");
		call(get("/api/routines"), 200);
		call(get("/api/routines/" + routineId), 200);
		call(put("/api/routines/" + routineId).content("{\"name\":\"Push\"}"), 200);
		routine = call(post("/api/routines/" + routineId + "/exercises").content(planBody(exerciseId, 2, 1, 2, List.of(2, 2))), 201);
		String planId = routine.get("exercises").get(0).get("id").asString();
		call(put("/api/routines/" + routineId + "/exercises/" + planId)
				.content(planBody(exerciseId, 2, 1, 2, List.of(2, 2))), 200);
		call(put("/api/routines/" + routineId + "/order").content(json(Map.of("exerciseIds", List.of(planId)))), 200);
		JsonNode session = call(post("/api/routines/" + routineId + "/sessions"), 201);
		String sessionId = session.get("id").asString();
		String sessionExerciseId = session.get("exercises").get(0).get("id").asString();
		assertThat(session.get("exercises").get(0).get("sets").get(0).get("actualReps").isNull()).isTrue();
		call(get("/api/routines/" + routineId + "/sessions"), 200);
		call(get("/api/sessions/" + sessionId), 200);
		for (int number = 1; number <= 2; number++) {
			call(put("/api/sessions/" + sessionId + "/exercises/" + sessionExerciseId + "/sets/" + number)
					.content("{\"completed\":true}"), 200);
		}
		call(post("/api/sessions/" + sessionId + "/finish"), 200);
		JsonNode progressions = call(get("/api/routines/" + routineId + "/progressions"), 200);
		String progressionId = progressions.get(0).get("id").asString();
		call(post("/api/progressions/" + progressionId + "/confirm").content("{}"), 200);
		JsonNode next = call(get("/api/routines/" + routineId), 200).get("exercises").get(0);
		assertThat(next.get("plannedLoad").decimalValue()).isEqualByComparingTo("25");
		assertThat(next.get("plannedReps").get(0).asInt()).isEqualTo(1);
		String nextSession = call(post("/api/routines/" + routineId + "/sessions"), 201).get("id").asString();
		call(post("/api/sessions/" + nextSession + "/cancel"), 200);
		call(delete("/api/routines/" + routineId + "/exercises/" + planId), 200);
		mvc.perform(get("/v3/api-docs"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.paths['/api/exercises'].post").exists())
				.andExpect(jsonPath("$.paths['/api/routines'].post.security[0].bearerAuth").isArray())
				.andExpect(jsonPath("$.paths['/api/sessions/{sessionId}/finish'].post").exists());
	}

	@Test
	void rejectsCrossUserReadsAndWritesForEveryAggregate() throws Exception {
		String exerciseId = createExercise("KG").get("id").asString();
		String routineId = call(post("/api/routines").content("{}"), 201).get("id").asString();
		String plan = planBody(exerciseId, 1, 1, 1, List.of(1));
		JsonNode routine = call(post("/api/routines/" + routineId + "/exercises").content(plan), 201);
		String planId = routine.get("exercises").get(0).get("id").asString();
		JsonNode session = call(post("/api/routines/" + routineId + "/sessions"), 201);
		String sessionId = session.get("id").asString();
		String sessionExerciseId = session.get("exercises").get(0).get("id").asString();
		String setPath = "/api/sessions/" + sessionId + "/exercises/" + sessionExerciseId + "/sets/1";
		call(put(setPath).content("{\"completed\":true}"), 200);
		call(post("/api/sessions/" + sessionId + "/finish"), 200);
		String progressionId = call(get("/api/routines/" + routineId + "/progressions"), 200).get(0).get("id").asString();
		token = newUserToken();
		assertThat(call(get("/api/routines"), 200).size()).isZero();
		assertThat(call(get("/api/exercises"), 200).size()).isZero();
		List<MockHttpServletRequestBuilder> requests = List.of(
				get("/api/exercises/" + exerciseId),
				put("/api/exercises/" + exerciseId).content(exerciseBody("KG", "Unauthorized")),
				get("/api/routines/" + routineId),
				put("/api/routines/" + routineId).content("{\"name\":\"Unauthorized\"}"),
				post("/api/routines/" + routineId + "/exercises").content(plan),
				put("/api/routines/" + routineId + "/exercises/" + planId).content(plan),
				delete("/api/routines/" + routineId + "/exercises/" + planId),
				put("/api/routines/" + routineId + "/order").content(json(Map.of("exerciseIds", List.of(planId)))),
				post("/api/routines/" + routineId + "/sessions"),
				get("/api/routines/" + routineId + "/sessions"),
				get("/api/sessions/" + sessionId),
				put(setPath).content("{\"completed\":true}"),
				post("/api/sessions/" + sessionId + "/finish"),
				post("/api/sessions/" + sessionId + "/cancel"),
				get("/api/routines/" + routineId + "/progressions"),
				post("/api/progressions/" + progressionId + "/confirm").content("{}"));
		for (MockHttpServletRequestBuilder request : requests) {
			call(request, 404);
		}
	}

	@ParameterizedTest
	@MethodSource("invalidPlans")
	void validatesSetCountRepRangeAndPerSetTargets(int count, int min, int max, List<Integer> reps) throws Exception {
		String exerciseId = createExercise("KG").get("id").asString();
		String routineId = call(post("/api/routines").content("{}"), 201).get("id").asString();
		call(post("/api/routines/" + routineId + "/exercises").content(planBody(exerciseId, count, min, max, reps)), 400);
		assertThat(call(get("/api/routines/" + routineId), 200).get("exercises").size()).isZero();
	}

	@Test
	void enforcesWholePlatesImmutableUnitsAndActualRepLimits() throws Exception {
		String exerciseId = createExercise("PLATES").get("id").asString();
		call(put("/api/exercises/" + exerciseId).content(exerciseBody("KG", "Same exercise")), 409);
		String routineId = call(post("/api/routines").content("{}"), 201).get("id").asString();
		String body = planBody(exerciseId, 1, 1, 100, List.of(100));
		call(post("/api/routines/" + routineId + "/exercises").content(body.replace("\"plannedLoad\":20", "\"plannedLoad\":1.5")), 400);
		call(post("/api/routines/" + routineId + "/exercises").content(body), 201);
		JsonNode session = call(post("/api/routines/" + routineId + "/sessions"), 201);
		String path = "/api/sessions/" + session.get("id").asString() + "/exercises/"
				+ session.get("exercises").get(0).get("id").asString() + "/sets/1";
		call(put(path).content("{\"completed\":true,\"actualReps\":101}"), 400);
		call(put(path).content("{\"completed\":true,\"actualLoad\":1.5}"), 400);
		call(put(path).content("{\"completed\":false,\"actualReps\":0}"), 400);
		call(put(path).content("{\"completed\":true,\"actualReps\":100}"), 200);
	}

	@Test
	void rejectsInvalidIncrementRulesAndUnknownFields() throws Exception {
		call(post("/api/exercises").content(exerciseBody("KG", "Exercise")
				.replace("\"increment\":5", "\"increment\":0")), 400);
		call(post("/api/exercises").content(exerciseBody("PLATES", "Exercise")
				.replace("\"increment\":5", "\"increment\":0.5")), 400);
		call(post("/api/exercises").content(json(Map.of(
				"name", "Exercise", "loadConvention", "MACHINE_DISPLAY", "loadUnit", "KG",
				"incrementRule", Map.of("type", "TIERED", "bands", List.of(Map.of("from", 10, "increment", 1)))))), 400);
		call(post("/api/routines").content("{\"name\":\"Push\",\"userId\":\"" + UUID.randomUUID() + "\"}"), 400);
	}

	@Test
	void requiresBearerAuthenticationOnWorkoutEndpoints() throws Exception {
		for (MockHttpServletRequestBuilder request : List.of(
				get("/api/exercises"), post("/api/exercises").content(exerciseBody("KG", "Exercise")),
				get("/api/routines"), post("/api/routines").content("{}"),
				get("/api/sessions/" + UUID.randomUUID()),
				post("/api/progressions/" + UUID.randomUUID() + "/confirm").content("{}"))) {
			mvc.perform(request.contentType(MediaType.APPLICATION_JSON)).andExpect(status().isUnauthorized());
		}
	}

	static Stream<Arguments> invalidPlans() {
		return Stream.of(
				Arguments.of(0, 6, 10, List.of()),
				Arguments.of(11, 6, 10, List.of()),
				Arguments.of(1, 0, 10, List.of(6)),
				Arguments.of(1, 6, 101, List.of(6)),
				Arguments.of(1, 10, 6, List.of(8)),
				Arguments.of(2, 6, 10, List.of(8)),
				Arguments.of(1, 6, 10, List.of(11)));
	}

	private JsonNode createExercise(String unit) throws Exception {
		return call(post("/api/exercises").content(exerciseBody(unit, "Exercise")), 201);
	}

	private String exerciseBody(String unit, String name) {
		return json(Map.of("name", name, "loadConvention", "MACHINE_DISPLAY", "loadUnit", unit,
				"incrementRule", Map.of("type", "FIXED", "increment", 5)));
	}

	private String planBody(String exerciseId, int count, int min, int max, List<Integer> reps) {
		return json(Map.of("exerciseId", exerciseId, "numberOfSets", count, "minReps", min, "maxReps", max,
				"plannedLoad", 20, "plannedReps", reps));
	}

	private String json(Object value) {
		return mapper.writeValueAsString(value);
	}

	private JsonNode call(MockHttpServletRequestBuilder request, int expected) throws Exception {
		String response = mvc.perform(request.header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON))
				.andExpect(status().is(expected))
				.andExpect(header().string("Cache-Control", "no-store"))
				.andReturn().getResponse().getContentAsString();
		return mapper.readTree(response);
	}

	private String newUserToken() {
		UUID id = users.create(new CreateUserRequest("Owner", UUID.randomUUID() + "@example.com",
				"a long password for tests")).id();
		Instant now = Instant.now();
		return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(),
				JwtClaimsSet.builder().issuer("reprumo").subject(id.toString()).issuedAt(now)
						.expiresAt(now.plusSeconds(3600)).build())).getTokenValue();
	}
}
