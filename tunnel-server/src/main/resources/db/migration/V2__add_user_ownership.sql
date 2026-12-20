-- NapTunnel Phase 5: Bind API keys to CodingNap user accounts (verified via CodingNap JWT)

ALTER TABLE api_keys ADD COLUMN owner_user_id BIGINT;
ALTER TABLE api_keys ADD COLUMN owner_username VARCHAR(150);

CREATE INDEX idx_api_keys_owner_user_id ON api_keys(owner_user_id);
