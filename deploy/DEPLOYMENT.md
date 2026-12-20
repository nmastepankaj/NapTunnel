# NapTunnel Production Deployment Guide (`codingnap.com` on Oracle Cloud)

## 1. Cloudflare DNS Records (`codingnap.com`)

In Cloudflare Dashboard → **DNS → Records**, add two `A` records pointing to your Oracle Cloud VM's public IPv4 (`<OCI_PUBLIC_IP>`):

| Type | Name | Content | Proxy Status | TTL |
| :--- | :--- | :--- | :--- | :--- |
| `A` | `tunnel` | `<OCI_PUBLIC_IP>` | **DNS only (Grey Cloud)** | Auto |
| `A` | `*.tunnel` | `<OCI_PUBLIC_IP>` | **DNS only (Grey Cloud)** | Auto |

> **Important:** Proxy Status **must** be **DNS only (Grey Cloud)** because Cloudflare Free Universal SSL does not cover 2nd-level wildcards (`*.tunnel.codingnap.com`) and proxying adds WebSocket idle-timeout / 100 MB upload limits. Caddy handles free Let's Encrypt wildcard TLS directly via Cloudflare DNS-01.

### Create Cloudflare API Token for Caddy
1. Go to Cloudflare Dashboard → **My Profile → API Tokens → Create Token**.
2. Choose **Create Custom Token**:
   - Permission: **Zone → DNS → Edit**
   - Zone Resources: **Include → Specific zone → `codingnap.com`**
3. Copy the token for `CLOUDFLARE_API_TOKEN` in `deploy/.env`.

---

## 2. Oracle Cloud (OCI) VCN Security List

In OCI Console → **Networking → Virtual Cloud Networks → Your VCN → Default Security List → Add Ingress Rules**:

| Source CIDR | IP Protocol | Destination Port | Purpose |
| :--- | :--- | :--- | :--- |
| `0.0.0.0/0` | TCP | `80` | HTTP → HTTPS redirect |
| `0.0.0.0/0` | TCP | `443` | HTTPS + WSS (`tunnel` & `*.tunnel`) |
| `0.0.0.0/0` | UDP | `443` | HTTP/3 (optional) |
| `<YOUR_IP>/32` | TCP | `22` | SSH |

---

## 3. Provision OCI Ubuntu VM & Deploy

SSH into your OCI VM and run:

```bash
git clone <your-repo-url> naptunnel
cd naptunnel

# Install Docker & open ports 80/443 in OCI's default iptables
chmod +x deploy/scripts/setup-oci-ubuntu.sh
./deploy/scripts/setup-oci-ubuntu.sh
newgrp docker

# Configure production secrets
cp .env.example deploy/.env
nano deploy/.env   # Fill DB_PASSWORD, NAPTUNNEL_ADMIN_KEY, CLOUDFLARE_API_TOKEN, ACME_EMAIL

# Build & start PostgreSQL, tunnel-server, and Caddy
cd deploy
docker compose up -d --build
docker compose logs -f caddy tunnel-server
```

---

## 4. Production Verification Checklist

1. **Verify DNS resolution:**
   ```bash
   dig +short tunnel.codingnap.com
   dig +short demo.tunnel.codingnap.com
   # Both should return <OCI_PUBLIC_IP>
   ```
2. **Verify wildcard TLS & control-plane health:**
   ```bash
   curl -fsS https://tunnel.codingnap.com/_tunnel/health
   # Expected: {"activeTunnels":0,"service":"naptunnel-server","status":"UP"}

   curl -Iv https://nonexistent.tunnel.codingnap.com/
   # Expected: valid Let's Encrypt wildcard cert for *.tunnel.codingnap.com + HTTP 404
   ```
3. **Mint your first API key:**
   ```bash
   curl -X POST https://tunnel.codingnap.com/_tunnel/admin/keys \
     -H "X-Admin-Key: <YOUR_NAPTUNNEL_ADMIN_KEY>" \
     -H "Content-Type: application/json" \
     -d '{"name":"my-laptop","maxTunnels":5}'
   ```
   Save the returned `apiKey` (`nt_live_...`) and `id`.
4. **(Optional) Reserve a custom subdomain:**
   ```bash
   curl -X POST https://tunnel.codingnap.com/_tunnel/admin/subdomains \
     -H "X-Admin-Key: <YOUR_NAPTUNNEL_ADMIN_KEY>" \
     -H "Content-Type: application/json" \
     -d '{"subdomain":"myapp","apiKeyId":"<API_KEY_ID>"}'
   ```
5. **Connect from your laptop:**
   ```bash
   naptunnel auth nt_live_... --server wss://tunnel.codingnap.com
   naptunnel http 8080 --subdomain myapp
   ```
6. **Verify end-to-end from an external network (e.g., phone on cellular):**
   Open `https://myapp.tunnel.codingnap.com/` and verify your local port `8080` responds over HTTPS!
