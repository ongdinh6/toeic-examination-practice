-- Learners who sign up themselves. The admin and the shared practice account stay in the config.
CREATE TABLE app_user (
    id             BIGSERIAL PRIMARY KEY,
    username       VARCHAR(30)  NOT NULL UNIQUE,  -- stored lowercase
    password_hash  VARCHAR(200) NOT NULL,         -- PasswordHasher format: pbkdf2_sha256$<iterations>$<salt>$<hash>
    locked         BOOLEAN      NOT NULL DEFAULT false,
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    last_login_at  TIMESTAMPTZ
);

-- Whose exam it is. NULL = the accounts from the config (admin / shared practice account), as before.
ALTER TABLE exam ADD COLUMN user_id BIGINT REFERENCES app_user (id) ON DELETE CASCADE;
CREATE INDEX idx_exam_user ON exam (user_id);
