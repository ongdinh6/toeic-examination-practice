-- Registered accounts can be made admins, and each has an animal icon (a key from auth.Avatars, e.g. "fox").
ALTER TABLE app_user ADD COLUMN role VARCHAR(20) NOT NULL DEFAULT 'LEARNER';  -- LEARNER | ADMIN
ALTER TABLE app_user ADD COLUMN avatar VARCHAR(20);                          -- NULL: derived from the username
