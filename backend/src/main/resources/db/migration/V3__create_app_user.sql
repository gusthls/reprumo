CREATE TABLE reprumo.app_user (
    id UUID PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    email VARCHAR(254) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_app_user_email UNIQUE (email),
    CONSTRAINT ck_app_user_name_not_blank CHECK (LENGTH(TRIM(name)) > 0),
    CONSTRAINT ck_app_user_email_normalized CHECK (email = LOWER(TRIM(email))),
    CONSTRAINT ck_app_user_email_not_blank CHECK (LENGTH(email) > 0),
    CONSTRAINT ck_app_user_password_hash_not_blank CHECK (LENGTH(password_hash) > 0)
);
