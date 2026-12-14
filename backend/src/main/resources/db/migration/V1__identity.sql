CREATE TABLE users (
    id              uuid PRIMARY KEY,
    email           varchar(254) NOT NULL,
    full_name       varchar(150) NOT NULL,
    password_hash   varchar(100) NOT NULL,
    enabled         boolean      NOT NULL,
    failed_attempts integer      NOT NULL,
    locked_until    timestamptz,
    created_at      timestamptz  NOT NULL,
    updated_at      timestamptz  NOT NULL,
    created_by      uuid,
    version         bigint       NOT NULL
);
CREATE UNIQUE INDEX users_email_uq ON users (lower(email));

CREATE TABLE user_roles (
    user_id uuid        NOT NULL REFERENCES users (id),
    role    varchar(30) NOT NULL,
    PRIMARY KEY (user_id, role)
);

CREATE TABLE refresh_tokens (
    id         uuid PRIMARY KEY,
    user_id    uuid        NOT NULL REFERENCES users (id),
    token_hash varchar(64) NOT NULL UNIQUE,
    family_id  uuid        NOT NULL,
    expires_at timestamptz NOT NULL,
    revoked_at timestamptz
);
CREATE INDEX refresh_tokens_family_idx ON refresh_tokens (family_id);
CREATE INDEX refresh_tokens_user_idx ON refresh_tokens (user_id);
