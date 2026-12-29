CREATE TABLE reprumo.exercise (
    id UUID PRIMARY KEY,
    name VARCHAR(120) NOT NULL,
    description VARCHAR(1000),
    load_convention VARCHAR(30) NOT NULL,
    load_unit VARCHAR(10) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT ck_exercise_name_not_blank CHECK (LENGTH(TRIM(name)) > 0),
    CONSTRAINT ck_exercise_load_convention CHECK (
        load_convention IN ('PER_DUMBBELL', 'TOTAL_BARBELL', 'MACHINE_DISPLAY')
    ),
    CONSTRAINT ck_exercise_load_unit CHECK (load_unit = 'KG'),
    CONSTRAINT ck_exercise_timestamps CHECK (updated_at >= created_at)
);
