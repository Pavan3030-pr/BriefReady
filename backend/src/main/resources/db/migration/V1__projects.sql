CREATE TABLE IF NOT EXISTS briefready_projects (
 id UUID PRIMARY KEY,
 owner_id UUID NOT NULL,
 name VARCHAR(120) NOT NULL CHECK (length(trim(name)) > 0),
 request_text TEXT NOT NULL DEFAULT '' CHECK (length(request_text) <= 12000),
 clarification TEXT NOT NULL DEFAULT '' CHECK (length(clarification) <= 6000),
 archived BOOLEAN NOT NULL DEFAULT FALSE,
 version BIGINT NOT NULL DEFAULT 0 CHECK (version >= 0),
 updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX IF NOT EXISTS briefready_projects_owner_updated_idx
 ON briefready_projects (owner_id, archived, updated_at DESC, id);

ALTER TABLE briefready_projects ADD COLUMN IF NOT EXISTS review_state TEXT NOT NULL DEFAULT '' CHECK (length(review_state) <= 500000);

CREATE TABLE IF NOT EXISTS briefready_accounts (
 id UUID PRIMARY KEY, email VARCHAR(254) UNIQUE NOT NULL, salt BYTEA NOT NULL,
 password_hash BYTEA NOT NULL, failures INTEGER NOT NULL DEFAULT 0, locked_until TIMESTAMPTZ
);
CREATE TABLE IF NOT EXISTS briefready_sessions (
 token_hash BYTEA PRIMARY KEY, account_id UUID NOT NULL REFERENCES briefready_accounts(id) ON DELETE CASCADE,
 expires_at TIMESTAMPTZ NOT NULL
);
CREATE INDEX IF NOT EXISTS briefready_sessions_account_idx ON briefready_sessions(account_id);
