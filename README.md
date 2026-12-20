# NapTunnel

**NapTunnel** is a self-hosted HTTP/HTTPS reverse-proxy tunnel (ngrok clone) built with **Java 21**, **Spring Boot 3.4**, **PostgreSQL 16**, **Picocli**, and **Caddy** (with automatic Cloudflare DNS-01 wildcard TLS).

Expose any local port to the internet in a single command:

```bash
naptunnel http 8080
# -> https://abc123.tunnel.codingnap.com -> http://localhost:8080
```

## Architecture

- **`tunnel-common`**: Zero-Spring shared library defining the binary-safe, 64 KB chunked WebSocket framing protocol (`FrameCodec`, `FrameType`, `HeaderFilter`).
- **`tunnel-server`**: Spring Boot 3.4 backend with Java 21 Virtual Threads, WebSocket control plane (`/_tunnel/connect`), HTTP reverse-proxy data plane (`*.tunnel.codingnap.com`), Flyway + PostgreSQL persistence (`api_keys`, `reserved_subdomains`, `tunnel_sessions`, `request_logs`), and an `X-Admin-Key`-protected Admin REST API.
- **`tunnel-cli`**: Lightweight Picocli CLI packaged as an executable fat JAR (`naptunnel-cli.jar`) using Java's built-in `HttpClient` + `WebSocket`, supporting persistent auth config (`~/.naptunnel/config.properties`) and automatic exponential-backoff reconnection.
- **`deploy/`**: Production Docker Compose stack (`postgres` + `tunnel-server` + custom `caddy` with `caddy-dns/cloudflare`), OCI Ubuntu firewall setup script, and deployment runbook.

---

## Quickstart (Local Development)

### 1. Build all modules
```bash
mvn clean package
```

### 2. Start local PostgreSQL & `tunnel-server`
```bash
docker compose -f deploy/docker-compose.dev.yml up -d
java -jar tunnel-server/target/tunnel-server-0.1.0-SNAPSHOT.jar
```

### 3. Mint an API key
```bash
curl -X POST http://localhost:8080/_tunnel/admin/keys \
  -H "X-Admin-Key: dev-admin-key-change-me" \
  -H "Content-Type: application/json" \
  -d '{"name":"local-dev","maxTunnels":5}'
```

### 4. Install & run the CLI
- **Windows (PowerShell):**
  ```powershell
  .\deploy\scripts\install-cli.ps1
  ```
- **macOS / Linux:**
  ```bash
  ./deploy/scripts/install-cli.sh
  ```

Authenticate once and open a tunnel to your local app (e.g. port `3000`):
```bash
naptunnel auth nt_live_<your-token> --server ws://localhost:8080
naptunnel http 3000 --subdomain myapp
```

Test it via `*.lvh.me` (resolves to `127.0.0.1` automatically):
```bash
curl http://myapp.lvh.me:8080/
```

---

## Production Deployment (`codingnap.com` on Oracle Cloud)

See [deploy/DEPLOYMENT.md](deploy/DEPLOYMENT.md) for the complete step-by-step guide covering:
- Cloudflare DNS records (`tunnel` and `*.tunnel` as **DNS-only / Grey Cloud**) & scoped DNS API token
- Oracle Cloud VCN Security List + Ubuntu `iptables` setup
- Launching the full Docker Compose stack with automatic Let's Encrypt wildcard HTTPS
- End-to-end verification tests

---

## Admin API Cheatsheet

All admin endpoints require `-H "X-Admin-Key: <NAPTUNNEL_ADMIN_KEY>"`:

| Method | Endpoint | Description |
| :--- | :--- | :--- |
| `POST` | `/_tunnel/admin/keys` | Create API key (`{"name":"...", "maxTunnels":3}`) |
| `GET` | `/_tunnel/admin/keys` | List API keys (prefixes & status only) |
| `DELETE` | `/_tunnel/admin/keys/{id}` | Revoke an API key |
| `POST` | `/_tunnel/admin/subdomains` | Reserve subdomain (`{"subdomain":"myapp", "apiKeyId":"..."}`) |
| `GET` | `/_tunnel/admin/subdomains` | List reserved subdomains |
| `DELETE` | `/_tunnel/admin/subdomains/{id}` | Release a reserved subdomain |
| `GET` | `/_tunnel/admin/sessions` | List recent/active tunnel sessions |
| `GET` | `/_tunnel/admin/sessions/{id}/logs` | List recent HTTP request logs for a session |
