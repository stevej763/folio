-- The single user. password_hash is NULL until the user sets a password: that is the "set-up needed"
-- state, in which APP_DEFAULT_PASSWORD gets past the login screen to choose one. Once a password is
-- stored, only that (hashed) password signs in.
CREATE TABLE app_user (
    id                   BIGSERIAL PRIMARY KEY,
    username             VARCHAR(64)  NOT NULL UNIQUE,
    password_hash        VARCHAR(100),
    password_changed_at  TIMESTAMPTZ,
    created_at           TIMESTAMPTZ  NOT NULL DEFAULT now()
);
