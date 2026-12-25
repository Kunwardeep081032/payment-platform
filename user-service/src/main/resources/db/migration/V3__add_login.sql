-- BCrypt hash of the user's password. Nullable only for users created before login existed; they cannot log in.
ALTER TABLE users ADD COLUMN password_hash VARCHAR(100);

-- Refresh tokens, stored as SHA-256 hashes so a database leak does not leak usable tokens.
-- Every login starts a family; each refresh replaces the token with a new one in the same family.
-- Presenting an already replaced token means it was stolen, so the whole family is revoked.
CREATE TABLE refresh_tokens (
    id         UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id    UUID        NOT NULL REFERENCES users (id),
    family_id  UUID        NOT NULL,
    token_hash VARCHAR(64) NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    revoked_at TIMESTAMPTZ,
    CONSTRAINT uq_refresh_tokens_hash UNIQUE (token_hash)
);

CREATE INDEX ix_refresh_tokens_family ON refresh_tokens (family_id);
