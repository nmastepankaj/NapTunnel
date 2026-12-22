-- NapTunnel Phase 6: Optional per-API-key override for tunnel proxy requests per minute (NULL = global default)

ALTER TABLE api_keys ADD COLUMN rate_limit_rpm INT;
