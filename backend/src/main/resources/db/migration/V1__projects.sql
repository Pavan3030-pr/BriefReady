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

CREATE TABLE IF NOT EXISTS briefready_project_versions (
 project_id UUID NOT NULL REFERENCES briefready_projects(id) ON DELETE CASCADE,
 version BIGINT NOT NULL, name VARCHAR(120) NOT NULL, request_text TEXT NOT NULL,
 clarification TEXT NOT NULL, archived BOOLEAN NOT NULL, updated_at TIMESTAMPTZ NOT NULL,
 review_state TEXT NOT NULL, PRIMARY KEY(project_id,version)
);
CREATE OR REPLACE FUNCTION briefready_capture_version() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
 INSERT INTO briefready_project_versions VALUES (NEW.id,NEW.version,NEW.name,NEW.request_text,NEW.clarification,NEW.archived,NEW.updated_at,NEW.review_state)
 ON CONFLICT DO NOTHING;
 RETURN NEW;
END;
$$;
DROP TRIGGER IF EXISTS briefready_version_capture ON briefready_projects;
CREATE TRIGGER briefready_version_capture AFTER INSERT OR UPDATE ON briefready_projects
 FOR EACH ROW EXECUTE FUNCTION briefready_capture_version();
INSERT INTO briefready_project_versions SELECT id,version,name,request_text,clarification,archived,updated_at,review_state FROM briefready_projects ON CONFLICT DO NOTHING;

CREATE TABLE IF NOT EXISTS briefready_reviewers (
 project_id UUID NOT NULL REFERENCES briefready_projects(id) ON DELETE CASCADE,
 account_id UUID NOT NULL REFERENCES briefready_accounts(id) ON DELETE CASCADE,
 PRIMARY KEY(project_id,account_id)
);
CREATE TABLE IF NOT EXISTS briefready_approvals (
 project_id UUID NOT NULL REFERENCES briefready_projects(id) ON DELETE CASCADE,
 version BIGINT NOT NULL, reviewer_id UUID NOT NULL,
 decision VARCHAR(12) NOT NULL CHECK(decision IN ('APPROVED','REJECTED')),
 comment TEXT NOT NULL CHECK(length(comment)<=2000),
 decided_at TIMESTAMPTZ NOT NULL DEFAULT now(),
 PRIMARY KEY(project_id,version,reviewer_id)
);

-- Support session expiry cleanup and reviewer inbox lookup without full scans.
CREATE INDEX IF NOT EXISTS briefready_sessions_expiry_idx ON briefready_sessions(expires_at);
CREATE INDEX IF NOT EXISTS briefready_reviewers_account_idx ON briefready_reviewers(account_id,project_id);
CREATE INDEX IF NOT EXISTS briefready_approvals_history_idx ON briefready_approvals(project_id,version DESC,decided_at DESC);
