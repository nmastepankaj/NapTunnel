-- NapTunnel Phase 6: Account-level configurable quotas (default 10 reserved subdomains per account)

CREATE TABLE account_quotas (
    owner_user_id   BIGINT PRIMARY KEY,
    owner_username  VARCHAR(150),
    max_subdomains  INT NOT NULL DEFAULT 10,
    updated_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_max_subdomains_positive CHECK (max_subdomains > 0)
);
