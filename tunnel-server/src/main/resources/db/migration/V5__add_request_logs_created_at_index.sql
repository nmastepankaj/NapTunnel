-- NapTunnel Phase 6: Index on request_logs(created_at) for fast 7-day retention cleanup

CREATE INDEX idx_request_logs_created_at ON request_logs(created_at);
