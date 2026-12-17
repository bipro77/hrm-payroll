-- End-to-end encrypted messaging and calls. The server holds public keys, passphrase-wrapped
-- private keys and ciphertext only: it has no column that could hold a readable message.

CREATE TABLE chat_keys (
    user_id             BIGINT PRIMARY KEY REFERENCES users (id) ON DELETE CASCADE,
    public_key          VARCHAR(256)  NOT NULL,
    wrapped_private_key VARCHAR(1024) NOT NULL,
    salt                VARCHAR(64)   NOT NULL,
    iv                  VARCHAR(32)   NOT NULL,
    iterations          INTEGER       NOT NULL,
    updated_at          TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE conversations (
    id              BIGSERIAL PRIMARY KEY,
    type            VARCHAR(10) NOT NULL,
    name            VARCHAR(80),
    direct_key      VARCHAR(50) UNIQUE,
    created_by      BIGINT NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    key_version     INTEGER NOT NULL DEFAULT 0,
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL,
    last_message_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE conversation_members (
    id                   BIGSERIAL PRIMARY KEY,
    conversation_id      BIGINT NOT NULL REFERENCES conversations (id) ON DELETE CASCADE,
    user_id              BIGINT NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    joined_at            TIMESTAMP WITH TIME ZONE NOT NULL,
    left_at              TIMESTAMP WITH TIME ZONE,
    last_read_message_id BIGINT NOT NULL DEFAULT 0,
    UNIQUE (conversation_id, user_id)
);
CREATE INDEX idx_members_user ON conversation_members (user_id);

CREATE TABLE conversation_keys (
    id                   BIGSERIAL PRIMARY KEY,
    conversation_id      BIGINT  NOT NULL REFERENCES conversations (id) ON DELETE CASCADE,
    user_id              BIGINT  NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    key_version          INTEGER NOT NULL,
    sender_id            BIGINT  NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    sender_public_key    VARCHAR(256) NOT NULL,
    recipient_public_key VARCHAR(256) NOT NULL,
    wrapped_key          VARCHAR(128) NOT NULL,
    iv                   VARCHAR(32)  NOT NULL,
    UNIQUE (conversation_id, user_id, key_version)
);

CREATE TABLE attachments (
    id              UUID PRIMARY KEY,
    conversation_id BIGINT NOT NULL REFERENCES conversations (id) ON DELETE CASCADE,
    uploader_id     BIGINT NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    data            BYTEA  NOT NULL,
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE messages (
    id              BIGSERIAL PRIMARY KEY,
    conversation_id BIGINT  NOT NULL REFERENCES conversations (id) ON DELETE CASCADE,
    sender_id       BIGINT  NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    key_version     INTEGER NOT NULL,
    iv              VARCHAR(32),
    ciphertext      VARCHAR(16000),
    attachment_id   UUID REFERENCES attachments (id) ON DELETE SET NULL,
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL,
    edited_at       TIMESTAMP WITH TIME ZONE,
    deleted_at      TIMESTAMP WITH TIME ZONE
);
CREATE INDEX idx_messages_conversation ON messages (conversation_id, id DESC);

CREATE TABLE calls (
    id              BIGSERIAL PRIMARY KEY,
    conversation_id BIGINT  NOT NULL REFERENCES conversations (id) ON DELETE CASCADE,
    started_by      BIGINT  NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    video           BOOLEAN NOT NULL,
    status          VARCHAR(10) NOT NULL,
    key_version     INTEGER NOT NULL,
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL,
    answered_at     TIMESTAMP WITH TIME ZONE,
    ended_at        TIMESTAMP WITH TIME ZONE
);
-- One live call per conversation, also when two people press the button at once.
CREATE UNIQUE INDEX uq_calls_live ON calls (conversation_id) WHERE status <> 'ENDED';

CREATE TABLE call_participants (
    id        BIGSERIAL PRIMARY KEY,
    call_id   BIGINT NOT NULL REFERENCES calls (id) ON DELETE CASCADE,
    user_id   BIGINT NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    status    VARCHAR(10) NOT NULL,
    joined_at TIMESTAMP WITH TIME ZONE,
    left_at   TIMESTAMP WITH TIME ZONE,
    UNIQUE (call_id, user_id)
);
CREATE INDEX idx_call_participants_user ON call_participants (user_id);

CREATE TABLE push_subscriptions (
    id         BIGSERIAL PRIMARY KEY,
    user_id    BIGINT NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    endpoint   VARCHAR(1000) NOT NULL UNIQUE,
    p256dh     VARCHAR(128)  NOT NULL,
    auth       VARCHAR(64)   NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX idx_push_user ON push_subscriptions (user_id);
