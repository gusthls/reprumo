package com.reprumo.backend.workout;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.annotation.Transactional;

import com.reprumo.backend.api.DomainException;
import com.reprumo.backend.exercise.CreateExerciseCommand;
import com.reprumo.backend.exercise.Exercise;
import com.reprumo.backend.exercise.ExerciseService;
import com.reprumo.backend.exercise.IncrementRule;
import com.reprumo.backend.exercise.LoadConvention;
import com.reprumo.backend.exercise.LoadUnit;
import com.reprumo.backend.user.CreateUserRequest;
import com.reprumo.backend.user.UserService;
import com.reprumo.backend.workout.WorkoutModels.Plan;
import com.reprumo.backend.workout.WorkoutModels.Progression;
import com.reprumo.backend.workout.WorkoutModels.ProgressionStatus;
import com.reprumo.backend.workout.WorkoutModels.Routine;
import com.reprumo.backend.workout.WorkoutModels.Session;
import com.reprumo.backend.workout.WorkoutModels.SessionStatus;
import com.reprumo.backend.workout.WorkoutRequests.ConfirmLoad;
import com.reprumo.backend.workout.WorkoutRequests.CreateRoutine;
import com.reprumo.backend.workout.WorkoutRequests.RenameRoutine;
import com.reprumo.backend.workout.WorkoutRequests.Reorder;
import com.reprumo.backend.workout.WorkoutRequests.SavePlan;
import com.reprumo.backend.workout.WorkoutRequests.SaveSet;

@SpringBootTest
@ActiveProfiles("test")
@TestPropertySource(locations = "classpath:application-test.properties")
@Transactional
class WorkoutServiceTests {

	@Autowired
	private WorkoutService service;

	@Autowired
	private ExerciseService exercises;

	@Autowired
	private UserService users;

	private UUID owner;

	@BeforeEach
	void createOwner() {
		owner = users.create(new CreateUserRequest("Owner", UUID.randomUUID() + "@example.com",
				"a long password for tests")).id();
	}

	@Test
	void defaultsToMinimumRepsAndKeepsDifferentPlansForReusedExercise() {
		Exercise exercise = exercise(LoadUnit.KG, fixed("5"));
		Routine first = service.create(owner, new CreateRoutine(null));
		Routine second = service.create(owner, new CreateRoutine(null));
		assertThat(first.name()).isEqualTo("Perfil 1");
		assertThat(second.name()).isEqualTo("Perfil 2");
		first = service.add(owner, first.id(), new SavePlan(exercise.id(), 3, 6, 10, decimal("20"), null));
		second = service.add(owner, second.id(), new SavePlan(exercise.id(), 2, 8, 12, decimal("30"), List.of(9, 8)));
		assertThat(first.exercises().getFirst().plannedReps()).containsExactly(6, 6, 6);
		assertThat(second.exercises().getFirst().plannedReps()).containsExactly(9, 8);
		assertThat(first.exercises().getFirst().plannedLoad()).isEqualByComparingTo("20");
		assertThat(second.exercises().getFirst().plannedLoad()).isEqualByComparingTo("30");
	}

	@Test
	void increasesOnlyTheLowestTargetBreakingTiesBySetNumber() {
		Routine routine = routine(List.of(8, 7, 7), 6, 10, fixed("5"));
		Session session = completeAll(service.start(owner, routine.id()));
		service.finish(owner, session.id());
		Plan next = service.get(owner, routine.id()).exercises().getFirst();
		assertThat(next.plannedReps()).containsExactly(8, 8, 7);
		assertThat(next.plannedLoad()).isEqualByComparingTo("20");
		assertThat(service.progressions(owner, routine.id())).isEmpty();
		assertThat(service.session(owner, session.id()).exercises().getFirst().sets())
				.extracting(WorkoutModels.SetResult::plannedReps).containsExactly(8, 7, 7);
		service.finish(owner, session.id());
		assertThat(service.get(owner, routine.id()).exercises().getFirst().plannedReps()).containsExactly(8, 8, 7);
	}

	@Test
	void recommendsAndConfirmsAdjustedLoadOnceWithoutChangingSessionHistory() {
		Routine routine = routine(List.of(10, 10), 6, 10, fixed("5"));
		Session session = completeAll(service.start(owner, routine.id()));
		Session finished = service.finish(owner, session.id());
		Progression pending = service.progressions(owner, routine.id()).getFirst();
		assertThat(pending.suggestedLoad()).isEqualByComparingTo("25");
		assertThat(pending.status()).isEqualTo(ProgressionStatus.PENDING);
		assertThat(pending.confirmedAt()).isNull();
		assertThat(service.get(owner, routine.id()).exercises().getFirst().plannedLoad()).isEqualByComparingTo("20");
		Progression confirmed = service.confirm(owner, pending.id(), new ConfirmLoad(decimal("22.5")));
		assertThat(confirmed.previousLoad()).isEqualByComparingTo("20");
		assertThat(confirmed.suggestedLoad()).isEqualByComparingTo("25");
		assertThat(confirmed.confirmedLoad()).isEqualByComparingTo("22.5");
		assertThat(confirmed.userAdjusted()).isTrue();
		assertThat(confirmed.confirmedAt()).isNotNull();
		assertThat(service.confirm(owner, pending.id(), new ConfirmLoad(decimal("22.5")))).isEqualTo(confirmed);
		assertThat(service.confirm(owner, pending.id(), new ConfirmLoad(null))).isEqualTo(confirmed);
		Plan next = service.get(owner, routine.id()).exercises().getFirst();
		assertThat(next.plannedLoad()).isEqualByComparingTo("22.5");
		assertThat(next.plannedReps()).containsExactly(6, 6);
		assertThat(service.session(owner, session.id())).isEqualTo(finished);
		assertThatThrownBy(() -> service.confirm(owner, pending.id(), new ConfirmLoad(decimal("30"))))
				.isInstanceOf(DomainException.class);
		assertThatThrownBy(() -> service.saveSet(owner, session.id(), session.exercises().getFirst().id(), 1,
				new SaveSet(true, 9, null))).isInstanceOf(DomainException.class);
	}

	@Test
	void automaticallyUsesSuggestedLoadWhenConfirmingWithoutAdjustment() {
		Routine routine = routine(List.of(10), 6, 10, fixed("5"));
		Session session = completeAll(service.start(owner, routine.id()));
		service.finish(owner, session.id());
		Progression pending = service.progressions(owner, routine.id()).getFirst();
		Progression confirmed = service.confirm(owner, pending.id(), new ConfirmLoad(null));
		assertThat(confirmed.confirmedLoad()).isEqualByComparingTo("25");
		assertThat(confirmed.userAdjusted()).isFalse();
		assertThat(service.confirm(owner, pending.id(), new ConfirmLoad(null))).isEqualTo(confirmed);
	}

	@Test
	void snapshotsExerciseNamesAndIncrementRulesInsteadOfReadingThemFromTheCatalogLater() {
		Routine routine = routine(List.of(10), 6, 10, fixed("5"));
		Session session = completeAll(service.start(owner, routine.id()));
		UUID exerciseId = routine.exercises().getFirst().exerciseId();
		exercises.update(owner, exerciseId, new CreateExerciseCommand("New name", null,
				LoadConvention.MACHINE_DISPLAY, LoadUnit.KG, fixed("10")));
		service.finish(owner, session.id());
		assertThat(service.session(owner, session.id()).exercises().getFirst().name()).isEqualTo("Exercise");
		assertThat(service.progressions(owner, routine.id()).getFirst().suggestedLoad()).isEqualByComparingTo("25");
		assertThat(service.get(owner, routine.id()).exercises().getFirst().name()).isEqualTo("New name");
	}

	@Test
	void allowsIncompleteWorkoutButOnlyProgressesFullyCompletedExercises() {
		Routine routine = routine(List.of(10), 6, 10, fixed("5"));
		Exercise other = exercise(LoadUnit.KG, fixed("2"));
		routine = service.add(owner, routine.id(), new SavePlan(other.id(), 2, 6, 10, decimal("10"), null));
		Session session = service.start(owner, routine.id());
		session = service.saveSet(owner, session.id(), session.exercises().getFirst().id(), 1, new SaveSet(true, null, null));
		Session finished = service.finish(owner, session.id());
		assertThat(finished.status()).isEqualTo(SessionStatus.COMPLETED);
		assertThat(finished.exercises().get(1).sets()).allSatisfy(set -> {
			assertThat(set.completed()).isFalse();
			assertThat(set.actualReps()).isNull();
			assertThat(set.actualLoad()).isNull();
		});
		assertThat(service.progressions(owner, routine.id())).hasSize(1);
		assertThat(service.get(owner, routine.id()).exercises().get(1).plannedReps()).containsExactly(6, 6);
	}

	@Test
	void preservesZeroRepsAsACompletedFailedSetAndCanClearCompletion() {
		Routine routine = routine(List.of(8, 8), 6, 10, fixed("5"));
		Session session = service.start(owner, routine.id());
		UUID exerciseId = session.exercises().getFirst().id();
		session = service.saveSet(owner, session.id(), exerciseId, 1, new SaveSet(true, 0, null));
		assertThat(session.exercises().getFirst().sets().getFirst().actualReps()).isZero();
		session = service.saveSet(owner, session.id(), exerciseId, 2, new SaveSet(true, null, null));
		session = service.saveSet(owner, session.id(), exerciseId, 2, new SaveSet(false, null, null));
		assertThat(session.exercises().getFirst().sets().get(1).actualReps()).isNull();
		service.finish(owner, session.id());
		assertThat(service.get(owner, routine.id()).exercises().getFirst().plannedReps()).containsExactly(8, 8);
		assertThat(service.progressions(owner, routine.id())).isEmpty();
	}

	@Test
	void doesNotProgressWhenActualLoadDiffersFromPlan() {
		Routine routine = routine(List.of(10), 6, 10, fixed("5"));
		Session session = service.start(owner, routine.id());
		service.saveSet(owner, session.id(), session.exercises().getFirst().id(), 1, new SaveSet(true, 10, decimal("15")));
		service.finish(owner, session.id());
		assertThat(service.progressions(owner, routine.id())).isEmpty();
		assertThat(service.get(owner, routine.id()).exercises().getFirst().plannedLoad()).isEqualByComparingTo("20");
	}

	@Test
	void locksPlanWhileSessionIsActiveAndPreservesSnapshotsAfterRenameAndCancellation() {
		Routine routine = routine(List.of(8), 6, 10, fixed("5"));
		Session session = service.start(owner, routine.id());
		Plan plan = routine.exercises().getFirst();
		assertThatThrownBy(() -> service.start(owner, routine.id())).isInstanceOf(DomainException.class);
		assertThatThrownBy(() -> service.remove(owner, routine.id(), plan.id())).isInstanceOf(DomainException.class);
		assertThatThrownBy(() -> service.update(owner, routine.id(), plan.id(),
				new SavePlan(plan.exerciseId(), 1, 6, 10, decimal("20"), List.of(9)))).isInstanceOf(DomainException.class);
		service.rename(owner, routine.id(), new RenameRoutine("Push"));
		assertThat(service.session(owner, session.id()).routineName()).isEqualTo(routine.name());
		service.cancel(owner, session.id());
		assertThat(service.cancel(owner, session.id()).status()).isEqualTo(SessionStatus.CANCELLED);
		assertThat(service.progressions(owner, routine.id())).isEmpty();
		assertThat(service.get(owner, routine.id()).exercises().getFirst().plannedReps()).containsExactly(8);
		assertThatThrownBy(() -> service.finish(owner, session.id())).isInstanceOf(DomainException.class);
		service.remove(owner, routine.id(), plan.id());
		assertThat(service.session(owner, session.id()).exercises()).hasSize(1);
	}

	@Test
	void newSessionSupersedesUnconfirmedRecommendationWithoutApplyingIt() {
		Routine routine = routine(List.of(10), 6, 10, fixed("5"));
		Session first = completeAll(service.start(owner, routine.id()));
		service.finish(owner, first.id());
		Progression recommendation = service.progressions(owner, routine.id()).getFirst();
		Session second = service.start(owner, routine.id());
		assertThat(second.exercises().getFirst().plannedLoad()).isEqualByComparingTo("20");
		assertThat(second.exercises().getFirst().sets().getFirst().plannedReps()).isEqualTo(10);
		assertThat(service.progressions(owner, routine.id()).getFirst().status()).isEqualTo(ProgressionStatus.SUPERSEDED);
		assertThatThrownBy(() -> service.confirm(owner, recommendation.id(), new ConfirmLoad(null)))
				.isInstanceOf(DomainException.class);
	}

	@Test
	void editingPlanSupersedesPendingRecommendationAndRemovalKeepsItsHistory() {
		Routine routine = routine(List.of(10), 6, 10, fixed("5"));
		Session session = completeAll(service.start(owner, routine.id()));
		service.finish(owner, session.id());
		Plan plan = routine.exercises().getFirst();
		service.update(owner, routine.id(), plan.id(), new SavePlan(plan.exerciseId(), 1, 6, 10, decimal("21"), List.of(8)));
		assertThat(service.progressions(owner, routine.id()).getFirst().status()).isEqualTo(ProgressionStatus.SUPERSEDED);
		service.remove(owner, routine.id(), plan.id());
		assertThat(service.progressions(owner, routine.id())).hasSize(1);
		assertThat(service.session(owner, session.id()).exercises().getFirst().plannedLoad()).isEqualByComparingTo("20");
	}

	@Test
	void manualProgressionRequiresAnExplicitHigherLoad() {
		Routine routine = routine(List.of(10), 6, 10, new IncrementRule(IncrementRule.Type.MANUAL, null, null));
		Session session = completeAll(service.start(owner, routine.id()));
		service.finish(owner, session.id());
		Progression pending = service.progressions(owner, routine.id()).getFirst();
		assertThat(pending.suggestedLoad()).isNull();
		assertThatThrownBy(() -> service.confirm(owner, pending.id(), new ConfirmLoad(null))).isInstanceOf(DomainException.class);
		assertThatThrownBy(() -> service.confirm(owner, pending.id(), new ConfirmLoad(decimal("20"))))
				.isInstanceOf(DomainException.class);
		assertThat(service.confirm(owner, pending.id(), new ConfirmLoad(decimal("21"))).confirmedLoad())
				.isEqualByComparingTo("21");
	}

	@Test
	void reordersExercisesAndRejectsDuplicatesOrIdsOutsideTheRoutine() {
		Routine routine = routine(List.of(8), 6, 10, fixed("5"));
		Exercise second = exercise(LoadUnit.LBS, fixed("5"));
		routine = service.add(owner, routine.id(), new SavePlan(second.id(), 1, 6, 10, decimal("10"), null));
		UUID routineId = routine.id();
		UUID firstId = routine.exercises().getFirst().id();
		UUID secondId = routine.exercises().get(1).id();
		assertThat(service.reorder(owner, routineId, new Reorder(List.of(secondId, firstId))).exercises())
				.extracting(Plan::id).containsExactly(secondId, firstId);
		assertThatThrownBy(() -> service.reorder(owner, routineId, new Reorder(List.of(firstId, firstId))))
				.isInstanceOf(DomainException.class);
		assertThatThrownBy(() -> service.reorder(owner, routineId, new Reorder(List.of(firstId, UUID.randomUUID()))))
				.isInstanceOf(DomainException.class);
		assertThat(service.remove(owner, routineId, firstId).exercises().getFirst().position()).isEqualTo(1);
	}

	@Test
	void neverExposesAnotherUsersRoutineExerciseSessionOrProgression() {
		Routine routine = routine(List.of(10), 6, 10, fixed("5"));
		Session session = completeAll(service.start(owner, routine.id()));
		service.finish(owner, session.id());
		Progression pending = service.progressions(owner, routine.id()).getFirst();
		UUID other = users.create(new CreateUserRequest("Other", UUID.randomUUID() + "@example.com",
				"a long password for tests")).id();
		assertThat(service.list(other)).isEmpty();
		assertThat(exercises.list(other)).isEmpty();
		assertNotFound(() -> service.get(other, routine.id()));
		assertNotFound(() -> exercises.get(other, routine.exercises().getFirst().exerciseId()));
		assertNotFound(() -> service.start(other, routine.id()));
		assertNotFound(() -> service.session(other, session.id()));
		assertNotFound(() -> service.progressions(other, routine.id()));
		assertNotFound(() -> service.confirm(other, pending.id(), new ConfirmLoad(null)));
		Routine ownRoutine = service.create(other, new CreateRoutine(null));
		assertNotFound(() -> service.add(other, ownRoutine.id(),
				new SavePlan(routine.exercises().getFirst().exerciseId(), 1, 6, 10, decimal("20"), null)));
	}

	private void assertNotFound(Runnable action) {
		assertThatThrownBy(action::run).isInstanceOfSatisfying(DomainException.class,
				exception -> assertThat(exception.status()).isEqualTo(HttpStatus.NOT_FOUND));
	}

	private Routine routine(List<Integer> reps, int min, int max, IncrementRule rule) {
		Exercise exercise = exercise(LoadUnit.KG, rule);
		Routine routine = service.create(owner, new CreateRoutine(null));
		return service.add(owner, routine.id(), new SavePlan(exercise.id(), reps.size(), min, max, decimal("20"), reps));
	}

	private Exercise exercise(LoadUnit unit, IncrementRule rule) {
		return exercises.create(owner, new CreateExerciseCommand("Exercise", null, LoadConvention.MACHINE_DISPLAY, unit, rule));
	}

	private Session completeAll(Session session) {
		for (WorkoutModels.SessionExercise exercise : session.exercises()) {
			for (WorkoutModels.SetResult set : exercise.sets()) {
				service.saveSet(owner, session.id(), exercise.id(), set.number(), new SaveSet(true, null, null));
			}
		}
		return service.session(owner, session.id());
	}

	private IncrementRule fixed(String amount) {
		return new IncrementRule(IncrementRule.Type.FIXED, decimal(amount), null);
	}

	private BigDecimal decimal(String value) {
		return new BigDecimal(value);
	}
}
