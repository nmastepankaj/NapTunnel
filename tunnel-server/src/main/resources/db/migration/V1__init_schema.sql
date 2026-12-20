-- NapTunnel Phase 2 initial schema (compatible with PostgreSQL 16 and H2 PostgreSQL mode)

CREATE TABLE api_keys (
    id              UUID PRIMARY KEY,
    name            VARCHAR(100) NOT NULL,
    key_prefix      VARCHAR(16)  NOT NULL,
    key_hash        VARCHAR(64)  NOT NULL UNIQUE,
    max_tunnels     INT          NOT NULL DEFAULT 3,
    is_active       BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at      TIMESTAMP WITH TIME ZONE  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    last_used_at    TIMESTAMP WITH TIME ZONE
);

CREATE TABLE reserved_subdomains (
    id              UUID PRIMARY KEY,
    subdomain       VARCHAR(63)  NOT NULL UNIQUE,
    api_key_id      UUID         NOT NULL REFERENCES api_keys(id) ON DELETE CASCADE,
    created_at      TIMESTAMP WITH TIME ZONE  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_subdomain_length CHECK (char_length(subdomain) BETWEEN 1 AND 63)
);

CREATE TABLE tunnel_sessions (
    id              UUID PRIMARY KEY,
    api_key_id      UUID         REFERENCES api_keys(id) ON DELETE SET NULL,
    subdomain       VARCHAR(63)  NOT NULL,
    local_port      INT          NOT NULL,
    client_ip       VARCHAR(45),
    status          VARCHAR(16)  NOT NULL,
    connected_at    TIMESTAMP WITH TIME ZONE  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    disconnected_at TIMESTAMP WITH TIME ZONE
);

CREATE INDEX idx_tunnel_sessions_status ON tunnel_sessions(status);
CREATE INDEX idx_tunnel_sessions_api_key_status ON tunnel_sessions(api_key_id, status);

CREATE TABLE request_logs (
    id              BIGSERIAL PRIMARY KEY,
    session_id      UUID         NOT NULL REFERENCES tunnel_sessions(id) ON DELETE CASCADE,
    request_id      UUID         NOT NULL,
    method          VARCHAR(10)  NOT NULL,
    path            TEXT         NOT NULL,
    status_code     INT,
    request_bytes   BIGINT       NOT NULL DEFAULT 0,
    response_bytes  BIGINT       NOT NULL DEFAULT 0,
    duration_ms     INT          NOT NULL,
    client_ip       VARCHAR(45),
    created_at      TIMESTAMP WITH TIME ZONE  NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_request_logs_session_created ON request_logs(session_id, created_at DESC);
