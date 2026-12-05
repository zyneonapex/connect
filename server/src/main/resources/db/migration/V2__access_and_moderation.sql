-- Replaces the closed beta allowlist with access modes, adds bans and the audit log.

ALTER TABLE beta_allowlist RENAME TO access_allowlist;
ALTER TABLE access_allowlist RENAME CONSTRAINT beta_allowlist_pkey TO access_allowlist_pkey;
ALTER TABLE access_allowlist ADD COLUMN added_by uuid REFERENCES users (id) ON DELETE SET NULL;

UPDATE users SET status = 'active' WHERE status = 'suspended';
ALTER TABLE users DROP CONSTRAINT users_status_check;
ALTER TABLE users ADD CONSTRAINT users_status_check CHECK (status IN ('active', 'deleted'));

CREATE TABLE server_settings (
    key         varchar(64) PRIMARY KEY,
    value       jsonb NOT NULL,
    updated_at  timestamptz NOT NULL DEFAULT now(),
    updated_by  uuid REFERENCES users (id) ON DELETE SET NULL
);

-- user_id has no foreign key on purpose: accounts can be banned before they ever sign in.
CREATE TABLE bans (
    id           uuid PRIMARY KEY DEFAULT uuidv7(),
    user_id      uuid NOT NULL,
    reason       varchar(500) NOT NULL CHECK (char_length(reason) > 0),
    created_at   timestamptz NOT NULL DEFAULT now(),
    expires_at   timestamptz,
    issued_by    uuid REFERENCES users (id) ON DELETE SET NULL,
    lifted_at    timestamptz,
    lifted_by    uuid REFERENCES users (id) ON DELETE SET NULL,
    lift_reason  varchar(500),
    CHECK (expires_at IS NULL OR expires_at > created_at)
);

CREATE INDEX bans_user_idx ON bans (user_id, created_at DESC);
CREATE INDEX bans_unlifted_idx ON bans (user_id) WHERE lifted_at IS NULL;

-- actor_id has no foreign key on purpose: the log must survive account deletion.
CREATE TABLE audit_log (
    id           uuid PRIMARY KEY DEFAULT uuidv7(),
    actor_id     uuid,
    action       varchar(64) NOT NULL,
    target_type  varchar(32),
    target_id    varchar(64),
    details      jsonb NOT NULL DEFAULT '{}'::jsonb,
    created_at   timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX audit_log_created_idx ON audit_log (created_at);
