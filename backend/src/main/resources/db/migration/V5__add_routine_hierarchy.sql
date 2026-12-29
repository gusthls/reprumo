ALTER TABLE reprumo.workout_routine ADD COLUMN parent_id UUID;
ALTER TABLE reprumo.workout_routine ADD CONSTRAINT uq_routine_owner UNIQUE (id, user_id);
ALTER TABLE reprumo.workout_routine ADD CONSTRAINT fk_routine_parent
    FOREIGN KEY (parent_id, user_id) REFERENCES reprumo.workout_routine(id, user_id);
ALTER TABLE reprumo.workout_routine ADD CONSTRAINT ck_routine_not_own_parent
    CHECK (parent_id IS NULL OR parent_id <> id);
CREATE INDEX ix_routine_parent ON reprumo.workout_routine(user_id, parent_id);
