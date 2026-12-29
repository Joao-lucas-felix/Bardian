-- Estrutura de contas, credenciais locais, roles, sessões e recuperação.
CREATE TABLE accounts (
    id uuid PRIMARY KEY,
    email text NOT NULL CHECK (btrim(email) <> ''),
    username text NOT NULL CHECK (btrim(username) <> ''),
    tag text NOT NULL CHECK (tag COLLATE "C" ~ '^[0-9]{4}$'),
    first_name text,
    last_name text,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL CHECK (updated_at >= created_at)
);

-- A mesma expressão serve à unicidade e à busca usada no login.
CREATE UNIQUE INDEX accounts_email_unique ON accounts (lower(email));
CREATE INDEX accounts_username_tag_idx ON accounts (username, tag);

CREATE TABLE password_credentials (
    account_id uuid PRIMARY KEY REFERENCES accounts (id) ON DELETE CASCADE,
    password_hash text NOT NULL CHECK (password_hash LIKE '$argon2id$%')
);

CREATE TABLE roles (
    name text PRIMARY KEY CHECK (btrim(name) <> '')
);

INSERT INTO roles (name) VALUES ('common_user'), ('admin');

CREATE TABLE account_roles (
    account_id uuid NOT NULL REFERENCES accounts (id) ON DELETE CASCADE,
    role_name text NOT NULL REFERENCES roles (name),
    PRIMARY KEY (account_id, role_name)
);

CREATE TABLE sessions (
    id uuid PRIMARY KEY,
    account_id uuid NOT NULL REFERENCES accounts (id) ON DELETE CASCADE,
    active_refresh_token_id uuid NOT NULL UNIQUE,
    created_at timestamptz NOT NULL,
    expires_at timestamptz NOT NULL CHECK (expires_at = created_at + interval '12 hours'),
    revoked_at timestamptz CHECK (revoked_at >= created_at)
);

CREATE INDEX sessions_account_idx ON sessions (account_id);
CREATE INDEX sessions_expiration_idx ON sessions (expires_at);

-- Cada identificador consumido acompanha a sessão até sua expiração.
CREATE TABLE consumed_refresh_tokens (
    token_id uuid PRIMARY KEY,
    session_id uuid NOT NULL REFERENCES sessions (id) ON DELETE CASCADE
);

CREATE INDEX consumed_refresh_tokens_session_idx ON consumed_refresh_tokens (session_id);

CREATE TABLE password_recovery_proofs (
    id uuid PRIMARY KEY,
    account_id uuid NOT NULL REFERENCES accounts (id) ON DELETE CASCADE,
    proof_hash bytea NOT NULL UNIQUE CHECK (octet_length(proof_hash) > 0),
    created_at timestamptz NOT NULL,
    expires_at timestamptz NOT NULL CHECK (expires_at = created_at + interval '30 minutes'),
    consumed_at timestamptz CHECK (consumed_at >= created_at AND consumed_at < expires_at),
    invalidated_at timestamptz CHECK (invalidated_at >= created_at),
    CHECK (consumed_at IS NULL OR invalidated_at IS NULL)
);

-- Ao gravar uma nova prova, a operação invalida a anterior na mesma transação.
CREATE UNIQUE INDEX password_recovery_one_open_per_account
    ON password_recovery_proofs (account_id)
    WHERE consumed_at IS NULL AND invalidated_at IS NULL;
CREATE INDEX password_recovery_expiration_idx ON password_recovery_proofs (expires_at);
