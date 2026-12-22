# NapTunnel Architecture

This document describes the end-to-end architecture of **NapTunnel** — a self-hosted HTTP/HTTPS reverse-proxy tunnel built by [CodingNap](https://codingnap.com).

---

## 1. High-Level System Topology

```mermaid
flowchart LR
    Visitor["Public Browser / Webhook\nhttps://myapp.tunnel.codingnap.com"]
    Web["tunnel-web (Vercel)\nhttps://naptunnel.codingnap.com\nNext.js 15 App Router"]
    CN["CodingNap Auth API\nhttps://api.codingnap.com\nDjango + SimpleJWT (HS256)"]

    subgraph OCI["OCI ARM64 VM (140.245.223.8)"]
        Nginx["Host Nginx (:80)\n301 HTTP -> HTTPS"]
        Caddy["Caddy (:443)\nCloudflare DNS-01 Wildcard TLS\n*.tunnel.codingnap.com"]
        Server["tunnel-server (:8080)\nSpring Boot 3.4 + Java 21 VT"]
        PG[("PostgreSQL 16\nFlyway V1–V3")]
        Redis[("Redis 7\nAtomic Token Bucket\nRate Limiter")]
    end

    subgraph Dev["Developer Machine"]
        CLI["tunnel-cli (GraalVM Native)\nnaptunnel http 3000"]
        Local["Local Service\nhttp://localhost:3000"]
    end

    Visitor -- "HTTP :80" --> Nginx
    Nginx -- "301 HTTPS" --> Caddy
    Visitor -- "HTTPS :443" --> Caddy
    Caddy -- "HTTP/WS proxy" --> Server
    Server <--> PG
    Server <--> Redis

    Web -- "Login / Register /\nForgot Password" --> CN
    Web -- "Bearer CodingNap JWT\n/_tunnel/api/**" --> Caddy

    CLI <-- "Outbound WSS (/_tunnel/connect)\n64 KB Binary Frames" --> Caddy
    CLI <-- "HTTP/1.1" --> Local
```

---

## 2. Monorepo Modules

| Module | Tech Stack | Responsibility |
| :--- | :--- | :--- |
| **`tunnel-common/`** | Java 21, Jackson | Zero-Spring shared framing library: binary-safe 64 KB chunked WebSocket protocol (`FrameCodec`, `FrameType`, `TunnelFrame`), hop-by-hop header filtering (`HeaderFilter`), and JSON payload DTO records. |
| **`tunnel-server/`** | Spring Boot 3.4.3, Java 21 Virtual Threads, Spring WebSocket, JPA/Flyway, PostgreSQL 16, Redis 7 | WebSocket control plane (`/_tunnel/connect`), wildcard HTTP reverse-proxy data plane (`*.tunnel.codingnap.com`), distributed Redis token-bucket rate limiter (`ratelimit/`), CodingNap HS256 JWT verification (`JwtTokenVerifier`), self-service User API (`/_tunnel/api/**`), Admin API (`/_tunnel/admin/**`), and CORS configuration. |
| **`tunnel-cli/`** | Java 21, Picocli, `java.net.http`, GraalVM Native Image | Standalone native CLI (`auth`, `http` commands), local config store (`~/.naptunnel/config.properties`), exponential-backoff auto-reconnect, and HTTP/1.1 local forwarder (`LocalHttpForwarder`). |
| **`tunnel-web/`** | Next.js 15 (App Router), React 19, TypeScript, Tailwind CSS | Public web UI hosted on Vercel (`naptunnel.codingnap.com`): landing page, `/docs`, CodingNap login/register/forgot-password, self-service dashboard (API keys, reserved subdomains, live sessions & request logs), SEO (`sitemap.xml`, `robots.txt`, dynamic OpenGraph image, JSON-LD), and hosted `/install.sh` + `/install.ps1`. |
| **`deploy/`** | Docker Compose, Caddy + `caddy-dns/cloudflare`, Nginx | Production containers, Cloudflare DNS-01 wildcard TLS config, host Nginx port-80 redirect, OCI update script, Homebrew formula, and deployment guide. |

---

## 3. Binary WebSocket Wire Protocol (`tunnel-common`)

Because a single outbound WebSocket carries multiplexed HTTP requests and arbitrary binary bodies (JSON, HTML, images, file uploads), NapTunnel uses a lightweight binary frame format defined in `FrameCodec`:

```
+-----------+------------------+--------------------+------------------+
| FrameType | Request ID (16B) | Payload Length (4B)| Payload (N bytes)|
|  (1 byte) |   UUID (MSB/LSB) |   Big-Endian int   |  JSON or Raw Bin |
+-----------+------------------+--------------------+------------------+
```

### Frame Types (`FrameType`)
- **Control Plane:** `TUNNEL_INIT`, `TUNNEL_REGISTERED`, `TUNNEL_ERROR`, `PING`, `PONG`
- **Data Plane (Streamed in 64 KB chunks):**
  - Request flow (Server → CLI): `HTTP_REQUEST_START` (JSON `HttpRequestMeta`) → zero or more `HTTP_REQUEST_BODY` (raw bytes) → `HTTP_REQUEST_END`
  - Response flow (CLI → Server): `HTTP_RESPONSE_START` (JSON `HttpResponseMeta`) → zero or more `HTTP_RESPONSE_BODY` (raw bytes) → `HTTP_RESPONSE_END` (or `HTTP_ERROR` on local connection failure)

---

## 4. End-to-End Request Lifecycle

```mermaid
sequenceDiagram
    participant Browser as Public Client
    participant Caddy as Caddy (TLS)
    participant Server as tunnel-server
    participant CLI as tunnel-cli
    participant Local as localhost:3000

    CLI->>Caddy: WSS /_tunnel/connect (Bearer nt_live_...)
    Caddy->>Server: Upgrade WebSocket
    CLI->>Server: TUNNEL_INIT { subdomain: "myapp", localPort: 3000 }
    Server->>Server: Validate SHA-256 API key & subdomain ownership
    Server-->>CLI: TUNNEL_REGISTERED { publicUrl: "https://myapp.tunnel.codingnap.com" }

    Browser->>Caddy: GET https://myapp.tunnel.codingnap.com/api/hello
    Caddy->>Server: Proxy HTTP request (Host: myapp.tunnel.codingnap.com)
    Server->>CLI: HTTP_REQUEST_START + HTTP_REQUEST_BODY + HTTP_REQUEST_END
    CLI->>Local: GET http://localhost:3000/api/hello (HTTP/1.1)
    Local-->>CLI: 200 OK + body
    CLI-->>Server: HTTP_RESPONSE_START + HTTP_RESPONSE_BODY + HTTP_RESPONSE_END
    Server-->>Caddy: 200 OK + body
    Caddy-->>Browser: 200 OK + body (HTTPS)
    Server->>Server: Persist RequestLogEntity (method, path, status, durationMs)
```

### Why Java 21 Virtual Threads?
Every incoming public HTTP request waits asynchronously for the CLI to stream response frames back over the WebSocket (`CompletableFuture` / `BlockingQueue` per `requestId`). Running Tomcat on Java 21 Virtual Threads lets `tunnel-server` handle thousands of concurrent in-flight tunneled requests with minimal memory overhead and straightforward blocking I/O code.

### Why HTTP/1.1 in `LocalHttpForwarder`?
Java's `HttpClient` defaults to HTTP/2 (`Upgrade: h2c`), which causes some local dev servers (such as Node.js HTTP/1.1 servers) to stall or time out. `LocalHttpForwarder` explicitly pins `.version(HttpClient.Version.HTTP_1_1)` for reliable forwarding across all local stacks.

---

## 5. Authentication & Multi-Tenant Isolation

NapTunnel uses two distinct authentication planes:

1. **Web Dashboard Auth (CodingNap JWT — HS256):**
   - Users register, sign in, and reset passwords against CodingNap's existing Django backend (`https://api.codingnap.com/api/reader/account/*`).
   - `tunnel-web` sends the CodingNap `access` JWT in `Authorization: Bearer <jwt>` to `https://tunnel.codingnap.com/_tunnel/api/**`.
   - `JwtTokenVerifier` validates the HS256 signature using `NAPTUNNEL_JWT_SECRET` (kept only in `deploy/.env` on the OCI VM) and extracts `user_id`, `username`, and `name`.
   - Every `/_tunnel/api/**` query filters by `owner_user_id` so users can only view/revoke their own API keys, subdomains, sessions, and request logs.
2. **CLI Tunnel Auth (Scoped API Keys):**
   - Keys are generated with a `nt_live_` prefix. Only the **SHA-256 hash** and short display prefix are stored in PostgreSQL (`api_keys.key_hash`); plaintext tokens are displayed once at creation.
   - Revoking a key marks `active = false`, immediately preventing future tunnel connections.
3. **Admin Auth (`X-Admin-Key`):**
   - `/_tunnel/admin/**` endpoints remain available for server operators using `NAPTUNNEL_ADMIN_KEY`.

---

## 6. Database Schema (PostgreSQL 16 + Flyway)

```mermaid
erDiagram
    api_keys ||--o{ reserved_subdomains : "owns"
    api_keys ||--o{ tunnel_sessions : "authenticates"
    tunnel_sessions ||--o{ request_logs : "records"

    api_keys {
        uuid id PK
        varchar name
        varchar key_prefix
        varchar key_hash UK
        int max_tunnels
        boolean active
        bigint owner_user_id
        varchar owner_username
        timestamptz created_at
        timestamptz last_used_at
    }

    reserved_subdomains {
        uuid id PK
        varchar subdomain UK
        uuid api_key_id FK
        timestamptz created_at
    }

    tunnel_sessions {
        uuid id PK
        uuid api_key_id FK
        varchar subdomain
        int local_port
        varchar client_ip
        varchar status
        timestamptz connected_at
        timestamptz disconnected_at
    }

    request_logs {
        bigserial id PK
        uuid session_id FK
        uuid request_id
        varchar method
        text path
        int status_code
        bigint request_bytes
        bigint response_bytes
        int duration_ms
        varchar client_ip
        timestamptz created_at
    }
```

---

## 7. Production Deployment & CI/CD

### OCI ARM64 VM (`tunnel.codingnap.com` & `*.tunnel.codingnap.com`)
- **DNS (Cloudflare):** `tunnel.codingnap.com` (`A`) and `*.tunnel.codingnap.com` (`A`) point directly to `140.245.223.8` (**DNS-only / gray cloud** so Caddy manages wildcard TLS directly via Cloudflare DNS-01).
- **Port 80 (Host Nginx):** Redirects `http://tunnel.codingnap.com` and `http://*.tunnel.codingnap.com` with `301` to `https://` while leaving co-hosted sites unaffected.
- **Port 443 (Dockerized Caddy):** Terminates TLS with Let's Encrypt wildcard certificates (`caddy-dns/cloudflare`) and reverse-proxies to `tunnel-server:8080`.
- **Updates:** `bash ~/naptunnel/deploy/scripts/update-server.sh` pulls `origin/main` (using `alpine/git` for SHA-256 compatibility), rebuilds `tunnel-server`, and restarts healthy containers via Docker Compose.

### Vercel (`naptunnel.codingnap.com`)
- Builds `tunnel-web/` automatically on every push to `main`.
- Serves the Next.js App Router UI, `/docs`, `/sitemap.xml`, `/robots.txt`, dynamic OpenGraph image, and the zero-Java installer scripts (`/install.sh`, `/install.ps1`).

### GitHub Actions CLI Release Pipeline (`.github/workflows/release-cli.yml`)
- Triggered on `v*` git tags (or manual dispatch).
- Runs a 4-OS **GraalVM 21 Native Image** matrix (`ubuntu-latest`, `macos-15`, `macos-15-intel`, `windows-latest`), smoke-tests each native executable (`--version`, `--help`), and publishes:
  - `naptunnel-linux-amd64.tar.gz`
  - `naptunnel-darwin-arm64.tar.gz`
  - `naptunnel-darwin-amd64.tar.gz`
  - `naptunnel-windows-amd64.zip`
  - `naptunnel-cli.jar` (universal Java 21+ fallback)
  - `checksums.txt` (SHA-256 hashes for verification & Homebrew formula)
