-- Apex Connect: initial schema. Requires PostgreSQL 18 (uuidv7()).
-- Migrations that have been rolled out are never modified, only followed by new ones.

CREATE TABLE users (
    id                    uuid PRIMARY KEY,
    name                  varchar(16) NOT NULL,
    role                  varchar(16) NOT NULL DEFAULT 'user'
                          CHECK (role IN ('user', 'moderator', 'admin')),
    status                varchar(16) NOT NULL DEFAULT 'active'
                          CHECK (status IN ('active', 'suspended', 'deleted')),
    presence_visibility   varchar(16) NOT NULL DEFAULT 'friends'
                          CHECK (presence_visibility IN ('friends', 'nobody')),
    activity_visibility   varchar(16) NOT NULL DEFAULT 'friends'
                          CHECK (activity_visibility IN ('friends', 'nobody')),
    friend_requests_from  varchar(16) NOT NULL DEFAULT 'everyone'
                          CHECK (friend_requests_from IN ('everyone', 'nobody')),
    created_at            timestamptz NOT NULL DEFAULT now(),
    last_login_at         timestamptz,
    deleted_at            timestamptz
);

CREATE INDEX users_name_lower_idx ON users (lower(name));

CREATE TABLE beta_allowlist (
    user_id   uuid PRIMARY KEY,
    note      varchar(200),
    added_at  timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE refresh_tokens (
    id            uuid PRIMARY KEY DEFAULT uuidv7(),
    user_id       uuid NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    family_id     uuid NOT NULL,
    token_hash    bytea NOT NULL UNIQUE CHECK (octet_length(token_hash) = 32),
    client_id     varchar(32) NOT NULL,
    device_name   varchar(64),
    created_at    timestamptz NOT NULL DEFAULT now(),
    last_used_at  timestamptz,
    expires_at    timestamptz NOT NULL,
    rotated_at    timestamptz,
    revoked_at    timestamptz
);

CREATE INDEX refresh_tokens_user_idx ON refresh_tokens (user_id);
CREATE INDEX refresh_tokens_family_idx ON refresh_tokens (family_id);

CREATE TABLE friendships (
    user_low      uuid NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    user_high     uuid NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    requested_by  uuid NOT NULL,
    status        varchar(16) NOT NULL CHECK (status IN ('pending', 'accepted')),
    created_at    timestamptz NOT NULL DEFAULT now(),
    accepted_at   timestamptz,
    PRIMARY KEY (user_low, user_high),
    CHECK (user_low < user_high),
    CHECK (requested_by IN (user_low, user_high))
);

CREATE INDEX friendships_user_high_idx ON friendships (user_high);

CREATE TABLE blocks (
    blocker_id  uuid NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    blocked_id  uuid NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    created_at  timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (blocker_id, blocked_id),
    CHECK (blocker_id <> blocked_id)
);

CREATE INDEX blocks_blocked_idx ON blocks (blocked_id);

CREATE TABLE conversations (
    id          uuid PRIMARY KEY DEFAULT uuidv7(),
    kind        varchar(16) NOT NULL CHECK (kind IN ('direct', 'group')),
    direct_key  varchar(73) UNIQUE,
    name        varchar(64),
    last_seq    bigint NOT NULL DEFAULT 0,
    created_at  timestamptz NOT NULL DEFAULT now(),
    CHECK ((kind = 'direct') = (direct_key IS NOT NULL))
);

CREATE TABLE conversation_members (
    conversation_id  uuid NOT NULL REFERENCES conversations (id) ON DELETE CASCADE,
    user_id          uuid NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    role             varchar(16) NOT NULL DEFAULT 'member' CHECK (role IN ('member', 'owner')),
    joined_at        timestamptz NOT NULL DEFAULT now(),
    last_read_seq    bigint NOT NULL DEFAULT 0,
    muted_until      timestamptz,
    PRIMARY KEY (conversation_id, user_id)
);

CREATE INDEX conversation_members_user_idx ON conversation_members (user_id);

CREATE TABLE messages (
    id               uuid PRIMARY KEY DEFAULT uuidv7(),
    conversation_id  uuid NOT NULL REFERENCES conversations (id) ON DELETE CASCADE,
    seq              bigint NOT NULL,
    sender_id        uuid REFERENCES users (id) ON DELETE SET NULL,
    kind             varchar(16) NOT NULL CHECK (kind IN ('text', 'resource', 'system')),
    body             text CHECK (char_length(body) <= 4000),
    payload          jsonb,
    client_nonce     uuid,
    reply_to         uuid REFERENCES messages (id) ON DELETE SET NULL,
    created_at       timestamptz NOT NULL DEFAULT now(),
    edited_at        timestamptz,
    deleted_at       timestamptz,
    UNIQUE (conversation_id, seq),
    UNIQUE (sender_id, client_nonce)
);

CREATE TABLE attachments (
    id               uuid PRIMARY KEY DEFAULT uuidv7(),
    uploader_id      uuid REFERENCES users (id) ON DELETE SET NULL,
    conversation_id  uuid NOT NULL REFERENCES conversations (id) ON DELETE CASCADE,
    message_id       uuid REFERENCES messages (id) ON DELETE SET NULL,
    file_name        varchar(255) NOT NULL,
    content_type     varchar(127) NOT NULL,
    size_bytes       bigint NOT NULL CHECK (size_bytes > 0),
    sha256           bytea NOT NULL CHECK (octet_length(sha256) = 32),
    storage_key      varchar(128) NOT NULL UNIQUE,
    status           varchar(16) NOT NULL DEFAULT 'uploading'
                     CHECK (status IN ('uploading', 'ready', 'deleted')),
    verdict          varchar(16) NOT NULL DEFAULT 'unknown'
                     CHECK (verdict IN ('unknown', 'verified', 'blocked')),
    created_at       timestamptz NOT NULL DEFAULT now(),
    expires_at       timestamptz NOT NULL
);

CREATE INDEX attachments_expires_idx ON attachments (expires_at) WHERE status <> 'deleted';
CREATE INDEX attachments_uploader_idx ON attachments (uploader_id) WHERE status <> 'deleted';

CREATE TABLE transfers (
    id               uuid PRIMARY KEY DEFAULT uuidv7(),
    offerer_id       uuid NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    conversation_id  uuid NOT NULL REFERENCES conversations (id) ON DELETE CASCADE,
    message_id       uuid REFERENCES messages (id) ON DELETE SET NULL,
    file_name        varchar(255) NOT NULL,
    size_bytes       bigint NOT NULL CHECK (size_bytes > 0),
    sha256           bytea NOT NULL CHECK (octet_length(sha256) = 32),
    chunk_size       integer NOT NULL CHECK (chunk_size > 0),
    chunk_count      integer NOT NULL CHECK (chunk_count > 0),
    chunk_hashes     bytea NOT NULL CHECK (octet_length(chunk_hashes) = chunk_count * 32),
    status           varchar(16) NOT NULL DEFAULT 'offered'
                     CHECK (status IN ('offered', 'revoked', 'expired')),
    created_at       timestamptz NOT NULL DEFAULT now(),
    expires_at       timestamptz NOT NULL
);

CREATE INDEX transfers_offerer_idx ON transfers (offerer_id) WHERE status = 'offered';

CREATE TABLE reports (
    id                uuid PRIMARY KEY DEFAULT uuidv7(),
    reporter_id       uuid REFERENCES users (id) ON DELETE SET NULL,
    reported_user_id  uuid REFERENCES users (id) ON DELETE SET NULL,
    conversation_id   uuid REFERENCES conversations (id) ON DELETE SET NULL,
    reason            varchar(32) NOT NULL
                      CHECK (reason IN ('spam', 'harassment', 'malware', 'inappropriate', 'other')),
    comment           varchar(1000),
    evidence          jsonb NOT NULL,
    status            varchar(16) NOT NULL DEFAULT 'open'
                      CHECK (status IN ('open', 'resolved', 'dismissed')),
    created_at        timestamptz NOT NULL DEFAULT now(),
    resolved_at       timestamptz,
    resolved_by       uuid REFERENCES users (id) ON DELETE SET NULL
);

CREATE INDEX reports_status_idx ON reports (status, created_at);
