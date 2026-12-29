ALTER TABLE reprumo.exercise ADD COLUMN user_id UUID REFERENCES reprumo.app_user(id);
ALTER TABLE reprumo.exercise ADD COLUMN increment_rule VARCHAR(10000) NOT NULL DEFAULT '{"type":"MANUAL","increment":null,"bands":[]}';
ALTER TABLE reprumo.exercise DROP CONSTRAINT ck_exercise_load_unit;
ALTER TABLE reprumo.exercise ADD CONSTRAINT ck_exercise_load_unit CHECK (load_unit IN ('KG', 'LBS', 'PLATES'));
ALTER TABLE reprumo.exercise ADD CONSTRAINT ck_exercise_plate_convention CHECK (
    load_unit <> 'PLATES' OR load_convention = 'MACHINE_DISPLAY');
CREATE INDEX ix_exercise_user ON reprumo.exercise(user_id);

CREATE TABLE reprumo.workout_routine (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES reprumo.app_user(id),
    name VARCHAR(120) NOT NULL CHECK (LENGTH(TRIM(name)) > 0),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX ix_routine_user ON reprumo.workout_routine(user_id);

CREATE TABLE reprumo.routine_exercise (
    id UUID PRIMARY KEY,
    routine_id UUID NOT NULL REFERENCES reprumo.workout_routine(id),
    exercise_id UUID NOT NULL REFERENCES reprumo.exercise(id),
    position INTEGER NOT NULL CHECK (position >= 1),
    min_reps INTEGER NOT NULL CHECK (min_reps BETWEEN 1 AND 100),
    max_reps INTEGER NOT NULL CHECK (max_reps BETWEEN min_reps AND 100),
    planned_load NUMERIC(9,3) NOT NULL CHECK (planned_load >= 0),
    planned_reps VARCHAR(100) NOT NULL,
    CONSTRAINT uq_routine_exercise UNIQUE (routine_id, exercise_id)
);
CREATE INDEX ix_routine_exercise_order ON reprumo.routine_exercise(routine_id, position);

CREATE TABLE reprumo.workout_session (
    id UUID PRIMARY KEY,
    routine_id UUID NOT NULL REFERENCES reprumo.workout_routine(id),
    routine_name VARCHAR(120) NOT NULL,
    status VARCHAR(20) NOT NULL CHECK (status IN ('IN_PROGRESS', 'COMPLETED', 'CANCELLED')),
    started_at TIMESTAMP WITH TIME ZONE NOT NULL,
    finished_at TIMESTAMP WITH TIME ZONE,
    CHECK ((status = 'IN_PROGRESS' AND finished_at IS NULL)
        OR (status <> 'IN_PROGRESS' AND finished_at IS NOT NULL))
);
CREATE INDEX ix_session_routine ON reprumo.workout_session(routine_id, started_at);

CREATE TABLE reprumo.session_exercise (
    id UUID PRIMARY KEY,
    session_id UUID NOT NULL REFERENCES reprumo.workout_session(id),
    routine_exercise_id UUID REFERENCES reprumo.routine_exercise(id) ON DELETE SET NULL,
    exercise_id UUID NOT NULL REFERENCES reprumo.exercise(id),
    name VARCHAR(120) NOT NULL,
    position INTEGER NOT NULL CHECK (position >= 1),
    load_unit VARCHAR(10) NOT NULL CHECK (load_unit IN ('KG', 'LBS', 'PLATES')),
    load_convention VARCHAR(30) NOT NULL CHECK (
        load_convention IN ('PER_DUMBBELL', 'TOTAL_BARBELL', 'MACHINE_DISPLAY')),
    min_reps INTEGER NOT NULL CHECK (min_reps BETWEEN 1 AND 100),
    max_reps INTEGER NOT NULL CHECK (max_reps BETWEEN min_reps AND 100),
    planned_load NUMERIC(9,3) NOT NULL CHECK (planned_load >= 0),
    increment_rule VARCHAR(10000) NOT NULL
);

CREATE TABLE reprumo.session_set (
    session_exercise_id UUID NOT NULL REFERENCES reprumo.session_exercise(id),
    set_number INTEGER NOT NULL CHECK (set_number BETWEEN 1 AND 10),
    planned_reps INTEGER NOT NULL CHECK (planned_reps BETWEEN 1 AND 100),
    completed BOOLEAN NOT NULL DEFAULT FALSE,
    actual_reps INTEGER CHECK (actual_reps BETWEEN 0 AND 100),
    actual_load NUMERIC(9,3) CHECK (actual_load >= 0),
    PRIMARY KEY (session_exercise_id, set_number),
    CHECK ((completed = FALSE AND actual_reps IS NULL AND actual_load IS NULL)
        OR (completed = TRUE AND actual_reps IS NOT NULL AND actual_load IS NOT NULL))
);

CREATE TABLE reprumo.load_progression (
    id UUID PRIMARY KEY,
    routine_id UUID NOT NULL REFERENCES reprumo.workout_routine(id),
    routine_exercise_id UUID REFERENCES reprumo.routine_exercise(id) ON DELETE SET NULL,
    session_exercise_id UUID NOT NULL UNIQUE REFERENCES reprumo.session_exercise(id),
    status VARCHAR(20) NOT NULL CHECK (status IN ('PENDING', 'CONFIRMED', 'SUPERSEDED')),
    previous_load NUMERIC(9,3) NOT NULL CHECK (previous_load >= 0),
    suggested_load NUMERIC(9,3) CHECK (suggested_load >= 0),
    confirmed_load NUMERIC(9,3) CHECK (confirmed_load >= 0),
    user_adjusted BOOLEAN NOT NULL DEFAULT FALSE,
    recommended_at TIMESTAMP WITH TIME ZONE NOT NULL,
    confirmed_at TIMESTAMP WITH TIME ZONE,
    CHECK ((status = 'CONFIRMED' AND confirmed_load IS NOT NULL AND confirmed_at IS NOT NULL)
        OR (status <> 'CONFIRMED' AND confirmed_load IS NULL AND confirmed_at IS NULL))
);
CREATE INDEX ix_progression_routine ON reprumo.load_progression(routine_id, recommended_at);
