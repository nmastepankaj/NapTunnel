# NapTunnel

**NapTunnel** is a production-ready, self-hosted HTTP/HTTPS reverse-proxy tunnel (ngrok alternative) built by **[CodingNap](https://codingnap.com)** using **Java 21**, **Spring Boot 3.4**, **PostgreSQL 16**, **Picocli + GraalVM Native Image**, **Caddy** (Cloudflare DNS-01 wildcard TLS), and **Next.js 15** (deployed on Vercel).

- **Web Dashboard & Docs:** https://naptunnel.codingnap.com
- **Tunnel Gateway:** `https://*.tunnel.codingnap.com` (`wss://tunnel.codingnap.com/_tunnel/connect`)

---

## Install CLI (No Java Required)

Standalone native binaries are built automatically via GraalVM Native Image on every release:

- **macOS / Linux:**
  ```bash
  curl -fsSL https://naptunnel.codingnap.com/install.sh | sh
  ```
- **Windows (PowerShell):**
  ```powershell
  irm https://naptunnel.codingnap.com/install.ps1 | iex
  ```
- **Universal JAR fallback (Java 21+):** Download `naptunnel-cli.jar` from [GitHub Releases](https://github.com/nmastepankaj/NapTunnel/releases/latest).
- **Homebrew formula:** Template provided in [deploy/homebrew/naptunnel.rb](deploy/homebrew/naptunnel.rb).

### Start Your First Tunnel
1. Sign up or log in at https://naptunnel.codingnap.com with your CodingNap account.
2. Create an API key (`nt_live_...`) in the **API Keys** tab.
3. Authenticate and forward a local port:
   ```bash
   naptunnel auth nt_live_<your-token> --server wss://tunnel.codingnap.com
   naptunnel http 3000 --subdomain myapp
   # -> https://myapp.tunnel.codingnap.com -> http://localhost:3000
   ```

---

## Repository Architecture

> See [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) for full architecture diagrams, binary wire protocol spec, request lifecycle, database ERD, and deployment topology.

| Module / Path | Stack | Responsibility |
| :--- | :--- | :--- |
| **`tunnel-common/`** | Java 21, Jackson | Zero-Spring shared library defining the binary-safe, 64 KB chunked WebSocket framing protocol (`FrameCodec`, `FrameType`, `HeaderFilter`, DTO records). |
| **`tunnel-server/`** | Spring Boot 3.4.3, Java 21 Virtual Threads, PostgreSQL 16, Flyway | WebSocket control plane (`/_tunnel/connect`), HTTP reverse-proxy data plane (`*.tunnel.codingnap.com`), CodingNap HS256 JWT verifier (`JwtTokenVerifier`), self-service User API (`/_tunnel/api/**`), Admin API (`/_tunnel/admin/**`), and CORS config. |
| **`tunnel-cli/`** | Java 21, Picocli, GraalVM Native Image | Standalone CLI (`auth`, `http` commands), HTTP/1.1 local forwarder (`LocalHttpForwarder`), persistent config (`~/.naptunnel/config.properties`), and automatic exponential-backoff reconnection. |
| **`tunnel-web/`** | Next.js 15 (App Router), React 19, TypeScript, Tailwind CSS | Public web UI hosted on Vercel (`naptunnel.codingnap.com`): landing page, `/docs`, CodingNap login/register/forgot-password, self-service dashboard (API keys, reserved subdomains, live sessions & request logs), SEO (`sitemap.xml`, `robots.txt`, dynamic OpenGraph image), and hosted `/install.sh` + `/install.ps1`. |
| **`deploy/`** | Docker Compose, Caddy + Cloudflare DNS-01, Nginx | Production container stack (`postgres:16-alpine`, `tunnel-server`, custom `caddy` with `caddy-dns/cloudflare`), host Nginx port-80 HTTP→HTTPS redirect config, update scripts, Homebrew formula, and deployment guide. |
| **`.github/workflows/release-cli.yml`** | GitHub Actions, GraalVM 21 | Multi-OS matrix building & smoke-testing native binaries for `linux-amd64`, `darwin-arm64`, `darwin-amd64`, `windows-amd64` + `naptunnel-cli.jar` + `checksums.txt`. |

---

## Authentication & Database Schema

- **User Auth (CodingNap Integration):** `tunnel-web` authenticates users against CodingNap's Django backend (`https://api.codingnap.com/api/reader/account/login`, `/register`, `/password_reset`). `tunnel-server` verifies the issued HS256 SimpleJWT access tokens directly using `NAPTUNNEL_JWT_SECRET` (set in `deploy/.env` on the server; never committed to Git).
- **Flyway Migrations (`tunnel-server/src/main/resources/db/migration/`):**
  - `V1__init_schema.sql`: `api_keys` (SHA-256 hashed tokens), `reserved_subdomains`, `tunnel_sessions`, `request_logs`.
  - `V2__add_user_ownership.sql`: Adds `owner_user_id` and `owner_username` columns + index on `api_keys` for multi-tenant user isolation.
  - `V3__add_api_key_rate_limit.sql`: Adds optional `rate_limit_rpm` column on `api_keys` for per-key tunnel throughput overrides.

### Distributed Rate Limiting (Redis 7)
NapTunnel enforces atomic token-bucket rate limiting via Redis (`token_bucket.lua`, with automatic in-memory fallback when `fail-open=true`) across all three ingress surfaces and returns `429 Too Many Requests` with `X-RateLimit-Limit`, `X-RateLimit-Remaining`, `X-RateLimit-Reset`, and `Retry-After` headers:
- **Public Tunnel Proxy (`*.tunnel.codingnap.com`):** Up to `5,000 RPM` (burst `500`) per API key and visitor IP, customizable per API key via `rate_limit_rpm`.
- **WebSocket Handshakes (`/_tunnel/connect`):** Per client IP (`20 RPM`, burst `10`) evaluated before DB lookup.
- **Control-Plane APIs:** User API `/_tunnel/api/**` (`60 RPM`, burst `20`) and Admin API `/_tunnel/admin/**` (`30 RPM`, burst `10`).
- **Log Retention & Pagination:** Request logs are paginated (`?page=0&size=25`) and automatically purged after **7 days** (`NAPTUNNEL_LOG_RETENTION_DAYS`).
- Configurable via `NAPTUNNEL_RATE_LIMIT_*` environment variables in `deploy/docker-compose.yml`.

---

## API Reference

### Self-Service User API (`Authorization: Bearer <CodingNap JWT>`)

| Method | Endpoint | Description |
| :--- | :--- | :--- |
| `GET` | `/_tunnel/api/me` | Return authenticated user profile and base tunnel domain |
| `GET` | `/_tunnel/api/keys` | List API keys owned by the current user |
| `POST` | `/_tunnel/api/keys` | Mint a new API key (`{"name":"MacBook"}`) — returns plaintext token once |
| `DELETE` | `/_tunnel/api/keys/{id}` | Revoke an owned API key |
| `GET` | `/_tunnel/api/subdomains` | List reserved subdomains owned by the current user |
| `POST` | `/_tunnel/api/subdomains` | Reserve a subdomain (`{"subdomain":"myapp","apiKeyId":"..."}`) |
| `DELETE` | `/_tunnel/api/subdomains/{id}` | Release an owned reserved subdomain |
| `GET` | `/_tunnel/api/sessions` | List active and recent tunnel sessions for the current user |
| `GET` | `/_tunnel/api/sessions/{id}/logs` | Inspect recent HTTP request logs for an owned session |

### Admin API (`X-Admin-Key: <NAPTUNNEL_ADMIN_KEY>`)

| Method | Endpoint | Description |
| :--- | :--- | :--- |
| `POST` | `/_tunnel/admin/keys` | Create API key (`{"name":"...", "maxTunnels":3, "rateLimitRpm":600}`) |
| `GET` | `/_tunnel/admin/keys` | List all API keys |
| `PATCH` | `/_tunnel/admin/keys/{id}/rate-limit` | Update or reset a key's custom RPM (`{"rateLimitRpm":1000}` or `null`) |
| `DELETE` | `/_tunnel/admin/keys/{id}` | Revoke any API key |
| `POST` | `/_tunnel/admin/subdomains` | Reserve subdomain (`{"subdomain":"myapp", "apiKeyId":"..."}`) |
| `GET` | `/_tunnel/admin/subdomains` | List all reserved subdomains |
| `DELETE` | `/_tunnel/admin/subdomains/{id}` | Release any reserved subdomain |
| `GET` | `/_tunnel/admin/sessions` | List all recent/active tunnel sessions |
| `GET` | `/_tunnel/admin/sessions/{id}/logs` | List recent HTTP request logs for any session |

---

## Local Development

### 1. Backend & CLI (Maven)
```bash
mvn clean test
mvn clean package
```

Start local PostgreSQL & `tunnel-server`:
```bash
docker compose -f deploy/docker-compose.dev.yml up -d
java -jar tunnel-server/target/tunnel-server-0.1.0-SNAPSHOT.jar
```

Build a native CLI binary locally (requires GraalVM 21):
```bash
mvn -Pnative -pl tunnel-common,tunnel-cli -am package -DskipTests
```

### 2. Web Dashboard (`tunnel-web/`)
```bash
cd tunnel-web
cp .env.local.example .env.local
npm install
npm run dev
```

---

## Production Deployment

- **Backend & Wildcard TLS (OCI ARM64 VM):** See [deploy/DEPLOYMENT.md](deploy/DEPLOYMENT.md) for Cloudflare DNS (`tunnel` and `*.tunnel` as DNS-only A records), Docker Compose (`postgres` + `tunnel-server` + `caddy` on port `443`), host Nginx port-80 HTTP→HTTPS redirect, and `deploy/scripts/update-server.sh`.
- **Web UI (Vercel):** Import this repository in Vercel, set **Root Directory** to `tunnel-web`, attach custom domain `naptunnel.codingnap.com`, and configure `NEXT_PUBLIC_CODINGNAP_API_URL` and `NEXT_PUBLIC_TUNNEL_API_URL`.
- **CLI Releases:** Push a git tag `vX.Y.Z` to trigger `.github/workflows/release-cli.yml`, which builds and attaches all native binaries + `checksums.txt` to GitHub Releases.
