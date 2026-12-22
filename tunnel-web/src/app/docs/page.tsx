import type { Metadata } from "next";
import Link from "next/link";
import { BookOpen, Terminal, Shield, Server, Wrench, KeyRound, Globe, Gauge } from "lucide-react";
import { Navbar } from "@/components/Navbar";
import { CopyButton } from "@/components/CopyButton";
import { CLI_RELEASE_URL, TUNNEL_WS_URL } from "@/lib/api";

export const metadata: Metadata = {
  title: "Documentation",
  description:
    "Complete NapTunnel documentation: zero-Java CLI installation for macOS, Linux, and Windows, API key authentication, reserved subdomains, request inspection, architecture, and self-hosting.",
  alternates: {
    canonical: "/docs",
  },
};

const NAV_ITEMS = [
  { id: "overview", label: "Overview" },
  { id: "install", label: "Installation" },
  { id: "auth", label: "Authentication & API Keys" },
  { id: "cli", label: "CLI Reference" },
  { id: "subdomains", label: "Subdomains & Logs" },
  { id: "quotas", label: "Quotas & Rate Limits" },
  { id: "architecture", label: "Architecture" },
  { id: "troubleshooting", label: "Troubleshooting" },
];

export default function DocsPage() {
  return (
    <div className="min-h-screen bg-zinc-950 text-zinc-100">
      <Navbar />

      <div className="mx-auto max-w-6xl px-4 py-12 sm:px-6 lg:grid lg:grid-cols-12 lg:gap-10">
        {/* Sidebar */}
        <aside className="hidden lg:col-span-3 lg:block">
          <div className="sticky top-24 space-y-1">
            <p className="mb-3 flex items-center gap-2 text-xs font-semibold uppercase tracking-wider text-zinc-400">
              <BookOpen className="h-3.5 w-3.5 text-indigo-400" />
              Documentation
            </p>
            {NAV_ITEMS.map((item) => (
              <a
                key={item.id}
                href={`#${item.id}`}
                className="block rounded-lg px-3 py-2 text-sm text-zinc-400 transition hover:bg-zinc-900 hover:text-white"
              >
                {item.label}
              </a>
            ))}
            <div className="pt-4">
              <Link
                href="/dashboard"
                className="inline-flex w-full items-center justify-center rounded-lg bg-indigo-600 px-3 py-2 text-xs font-semibold text-white transition hover:bg-indigo-500"
              >
                Open Dashboard →
              </Link>
            </div>
          </div>
        </aside>

        {/* Main Content */}
        <main className="space-y-14 lg:col-span-9">
          {/* Overview */}
          <section id="overview" className="scroll-mt-24">
            <div className="inline-flex items-center gap-2 rounded-full border border-indigo-500/30 bg-indigo-500/10 px-3 py-1 text-xs font-medium text-indigo-300">
              NapTunnel Docs
            </div>
            <h1 className="mt-4 text-3xl font-bold tracking-tight text-white sm:text-4xl">
              Expose Localhost Over Instant HTTPS
            </h1>
            <p className="mt-4 text-base leading-7 text-zinc-400">
              <strong className="text-zinc-200">NapTunnel</strong> is an open,
              self-hosted HTTP/HTTPS reverse-proxy tunnel built by{" "}
              <a
                href="https://codingnap.com"
                target="_blank"
                rel="noreferrer"
                className="text-indigo-400 hover:underline"
              >
                CodingNap
              </a>
              . It opens a secure outbound WebSocket from your machine to{" "}
              <code className="text-zinc-200">tunnel.codingnap.com</code> and
              routes public HTTPS traffic on{" "}
              <code className="text-zinc-200">*.tunnel.codingnap.com</code>{" "}
              directly to your local port — ideal for webhook testing, mobile
              device previews, and sharing work-in-progress demos.
            </p>
          </section>

          {/* Installation */}
          <section id="install" className="scroll-mt-24 space-y-5 border-t border-zinc-800/80 pt-10">
            <h2 className="flex items-center gap-2.5 text-2xl font-bold text-white">
              <Terminal className="h-5 w-5 text-indigo-400" />
              Installation
            </h2>
            <p className="text-sm leading-6 text-zinc-400">
              NapTunnel ships as standalone native binaries compiled with
              GraalVM Native Image for macOS (Apple Silicon &amp; Intel), Linux
              (x86_64), and Windows (x86_64).{" "}
              <strong className="text-zinc-200">No Java installation required.</strong>
            </p>

            <div className="space-y-4">
              <div>
                <div className="flex items-center justify-between">
                  <span className="text-xs font-semibold uppercase tracking-wider text-zinc-400">
                    macOS / Linux (Recommended)
                  </span>
                  <CopyButton
                    value="curl -fsSL https://naptunnel.codingnap.com/install.sh | sh"
                    label="Copy"
                  />
                </div>
                <pre className="mt-1.5 overflow-x-auto rounded-lg border border-zinc-800 bg-zinc-900 p-3.5 font-mono text-xs text-emerald-300">
                  curl -fsSL https://naptunnel.codingnap.com/install.sh | sh
                </pre>
              </div>

              <div>
                <div className="flex items-center justify-between">
                  <span className="text-xs font-semibold uppercase tracking-wider text-zinc-400">
                    Windows PowerShell (Recommended)
                  </span>
                  <CopyButton
                    value="irm https://naptunnel.codingnap.com/install.ps1 | iex"
                    label="Copy"
                  />
                </div>
                <pre className="mt-1.5 overflow-x-auto rounded-lg border border-zinc-800 bg-zinc-900 p-3.5 font-mono text-xs text-cyan-300">
                  irm https://naptunnel.codingnap.com/install.ps1 | iex
                </pre>
              </div>

              <div>
                <span className="text-xs font-semibold uppercase tracking-wider text-zinc-400">
                  Manual Binary / Universal JAR Fallback
                </span>
                <p className="mt-1 text-sm text-zinc-400">
                  Download platform archives directly from{" "}
                  <a
                    href="https://github.com/nmastepankaj/NapTunnel/releases/latest"
                    target="_blank"
                    rel="noreferrer"
                    className="text-indigo-400 hover:underline"
                  >
                    GitHub Releases
                  </a>
                  , or grab the universal{" "}
                  <a
                    href={CLI_RELEASE_URL}
                    className="text-indigo-400 hover:underline"
                  >
                    naptunnel-cli.jar
                  </a>{" "}
                  (requires Java 21+ for ARM64 Linux or other platforms).
                </p>
              </div>
            </div>
          </section>

          {/* Authentication */}
          <section id="auth" className="scroll-mt-24 space-y-5 border-t border-zinc-800/80 pt-10">
            <h2 className="flex items-center gap-2.5 text-2xl font-bold text-white">
              <KeyRound className="h-5 w-5 text-indigo-400" />
              Authentication &amp; API Keys
            </h2>
            <ol className="list-decimal space-y-2.5 pl-5 text-sm leading-6 text-zinc-300">
              <li>
                <Link href="/register" className="text-indigo-400 hover:underline">
                  Create a CodingNap account
                </Link>{" "}
                (or{" "}
                <Link href="/login" className="text-indigo-400 hover:underline">
                  sign in
                </Link>{" "}
                with your existing CodingNap credentials).
              </li>
              <li>
                Open the{" "}
                <Link href="/dashboard" className="text-indigo-400 hover:underline">
                  Dashboard
                </Link>{" "}
                → <strong>API Keys</strong> tab → create a new key (e.g.{" "}
                <code className="text-zinc-200">MacBook Pro</code>). Copy the{" "}
                <code className="text-emerald-300">nt_live_...</code> token — it
                is shown only once.
              </li>
              <li>Save the token in your CLI once:</li>
            </ol>

            <div>
              <div className="flex items-center justify-between">
                <span className="text-xs font-semibold uppercase tracking-wider text-zinc-400">
                  Save CLI credentials
                </span>
                <CopyButton
                  value={`naptunnel auth <YOUR_API_KEY> --server ${TUNNEL_WS_URL}`}
                  label="Copy"
                />
              </div>
              <pre className="mt-1.5 overflow-x-auto rounded-lg border border-zinc-800 bg-zinc-900 p-3.5 font-mono text-xs text-zinc-200">
                {`naptunnel auth <YOUR_API_KEY> --server ${TUNNEL_WS_URL}`}
              </pre>
              <p className="mt-2 text-xs text-zinc-500">
                Credentials are stored locally at{" "}
                <code className="text-zinc-400">~/.naptunnel/config.properties</code>.
                You can revoke compromised keys anytime from your dashboard.
              </p>
            </div>
          </section>

          {/* CLI Reference */}
          <section id="cli" className="scroll-mt-24 space-y-5 border-t border-zinc-800/80 pt-10">
            <h2 className="flex items-center gap-2.5 text-2xl font-bold text-white">
              <Globe className="h-5 w-5 text-indigo-400" />
              CLI Reference
            </h2>

            <div className="overflow-x-auto rounded-xl border border-zinc-800">
              <table className="w-full text-left text-sm">
                <thead className="border-b border-zinc-800 bg-zinc-900/80 text-xs uppercase tracking-wider text-zinc-400">
                  <tr>
                    <th className="px-4 py-3">Command</th>
                    <th className="px-4 py-3">Description</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-zinc-800/80 font-mono text-xs">
                  <tr>
                    <td className="px-4 py-3 text-emerald-300">
                      naptunnel http 3000
                    </td>
                    <td className="px-4 py-3 font-sans text-zinc-300">
                      Expose <code>http://localhost:3000</code> on a random HTTPS
                      subdomain.
                    </td>
                  </tr>
                  <tr>
                    <td className="px-4 py-3 text-emerald-300">
                      naptunnel http 8080 --subdomain myapp
                    </td>
                    <td className="px-4 py-3 font-sans text-zinc-300">
                      Request <code>https://myapp.tunnel.codingnap.com</code>{" "}
                      (works for free subdomains or ones reserved to your API
                      key).
                    </td>
                  </tr>
                  <tr>
                    <td className="px-4 py-3 text-emerald-300">
                      naptunnel http 5173 --host 127.0.0.1
                    </td>
                    <td className="px-4 py-3 font-sans text-zinc-300">
                      Forward traffic to a custom local host/IP instead of{" "}
                      <code>localhost</code>.
                    </td>
                  </tr>
                  <tr>
                    <td className="px-4 py-3 text-emerald-300">
                      naptunnel auth &lt;token&gt; --server {TUNNEL_WS_URL}
                    </td>
                    <td className="px-4 py-3 font-sans text-zinc-300">
                      Configure your API key and tunnel server WebSocket URL.
                    </td>
                  </tr>
                  <tr>
                    <td className="px-4 py-3 text-emerald-300">
                      naptunnel --version
                    </td>
                    <td className="px-4 py-3 font-sans text-zinc-300">
                      Print installed CLI version.
                    </td>
                  </tr>
                </tbody>
              </table>
            </div>

            <p className="text-sm text-zinc-400">
              If your network drops briefly, the CLI automatically reconnects
              using exponential backoff and restores your tunnel session.
            </p>
          </section>

          {/* Subdomains & Logs */}
          <section id="subdomains" className="scroll-mt-24 space-y-4 border-t border-zinc-800/80 pt-10">
            <h2 className="flex items-center gap-2.5 text-2xl font-bold text-white">
              <Shield className="h-5 w-5 text-indigo-400" />
              Reserved Subdomains &amp; Request Inspection
            </h2>
            <p className="text-sm leading-6 text-zinc-400">
              From your{" "}
              <Link href="/dashboard" className="text-indigo-400 hover:underline">
                Dashboard
              </Link>
              :
            </p>
            <ul className="list-disc space-y-2 pl-5 text-sm leading-6 text-zinc-300">
              <li>
                <strong>Reserve Subdomains:</strong> Claim a permanent name like{" "}
                <code className="text-indigo-300">myapp.tunnel.codingnap.com</code>{" "}
                bound to one of your active API keys so no one else can claim
                it.
              </li>
              <li>
                <strong>Active Tunnels &amp; Request Logs:</strong> Monitor
                online and recent sessions in real time and inspect each
                forwarded HTTP request (method, path, HTTP status code, and
                round-trip latency in milliseconds).
              </li>
            </ul>
          </section>

          {/* Quotas & Rate Limits */}
          <section id="quotas" className="scroll-mt-24 space-y-4 border-t border-zinc-800/80 pt-10">
            <h2 className="flex items-center gap-2.5 text-2xl font-bold text-white">
              <Gauge className="h-5 w-5 text-indigo-400" />
              Quotas &amp; Rate Limits
            </h2>
            <p className="text-sm leading-6 text-zinc-400">
              Every CodingNap account comes with generous defaults out of the
              box. Account-level subdomain limits and per-API-key throughput
              quotas are stored in PostgreSQL and can be customized per account.
            </p>

            <div className="overflow-x-auto rounded-xl border border-zinc-800 bg-zinc-900/40">
              <table className="w-full text-left text-sm">
                <thead className="border-b border-zinc-800 bg-zinc-900/80 text-xs uppercase tracking-wider text-zinc-400">
                  <tr>
                    <th className="px-4 py-3">Resource / Surface</th>
                    <th className="px-4 py-3">Default Allowance</th>
                    <th className="px-4 py-3">Notes</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-zinc-800/80 text-zinc-300">
                  <tr>
                    <td className="px-4 py-3 font-medium text-white">Reserved Subdomains</td>
                    <td className="px-4 py-3 font-mono text-xs text-indigo-300">10 per account</td>
                    <td className="px-4 py-3 text-xs text-zinc-400">Configurable per account in DB; random subdomains are unlimited.</td>
                  </tr>
                  <tr>
                    <td className="px-4 py-3 font-medium text-white">Concurrent Tunnels</td>
                    <td className="px-4 py-3 font-mono text-xs text-indigo-300">3 per API key</td>
                    <td className="px-4 py-3 text-xs text-zinc-400">Create separate keys for multiple machines or services.</td>
                  </tr>
                  <tr>
                    <td className="px-4 py-3 font-medium text-white">Public Proxy Throughput</td>
                    <td className="px-4 py-3 font-mono text-xs text-emerald-300">5,000 req/min (burst 500)</td>
                    <td className="px-4 py-3 text-xs text-zinc-400">Enforced via distributed Redis token bucket; customizable per API key.</td>
                  </tr>
                  <tr>
                    <td className="px-4 py-3 font-medium text-white">Request Log Retention</td>
                    <td className="px-4 py-3 font-mono text-xs text-cyan-300">7 days (paginated)</td>
                    <td className="px-4 py-3 text-xs text-zinc-400">Browse all session logs with page/size pagination; logs older than 7 days are purged automatically.</td>
                  </tr>
                  <tr>
                    <td className="px-4 py-3 font-medium text-white">Max Request Payload</td>
                    <td className="px-4 py-3 font-mono text-xs text-zinc-200">25 MB</td>
                    <td className="px-4 py-3 text-xs text-zinc-400">Streamed in 64 KB binary-safe WebSocket chunks.</td>
                  </tr>
                  <tr>
                    <td className="px-4 py-3 font-medium text-white">Control-Plane API &amp; WS</td>
                    <td className="px-4 py-3 font-mono text-xs text-zinc-200">60 req/min API · 20/min WS</td>
                    <td className="px-4 py-3 text-xs text-zinc-400">Protects account endpoints and WebSocket handshakes.</td>
                  </tr>
                </tbody>
              </table>
            </div>

            <p className="text-xs leading-6 text-zinc-400">
              All rate-limited responses include standard{" "}
              <code className="text-zinc-200">X-RateLimit-Limit</code>,{" "}
              <code className="text-zinc-200">X-RateLimit-Remaining</code>, and{" "}
              <code className="text-zinc-200">X-RateLimit-Reset</code> headers.
              Exceeded limits return HTTP{" "}
              <code className="text-zinc-200">429 Too Many Requests</code> with a{" "}
              <code className="text-zinc-200">Retry-After</code> header.
            </p>
          </section>

          {/* Architecture */}
          <section id="architecture" className="scroll-mt-24 space-y-4 border-t border-zinc-800/80 pt-10">
            <h2 className="flex items-center gap-2.5 text-2xl font-bold text-white">
              <Server className="h-5 w-5 text-indigo-400" />
              Architecture Overview
            </h2>
            <div className="grid gap-4 sm:grid-cols-2">
              <div className="rounded-xl border border-zinc-800 bg-zinc-900/50 p-4">
                <h3 className="text-sm font-semibold text-white">
                  tunnel-common
                </h3>
                <p className="mt-1.5 text-xs leading-5 text-zinc-400">
                  Zero-Spring shared framing library implementing binary-safe,
                  64 KB chunked WebSocket frames for streaming HTTP requests and
                  responses.
                </p>
              </div>
              <div className="rounded-xl border border-zinc-800 bg-zinc-900/50 p-4">
                <h3 className="text-sm font-semibold text-white">
                  tunnel-server
                </h3>
                <p className="mt-1.5 text-xs leading-5 text-zinc-400">
                  Spring Boot 3.4 + Java 21 Virtual Threads + PostgreSQL 16 +
                  Flyway. Verifies CodingNap HS256 JWTs for self-service APIs
                  and proxies <code>*.tunnel.codingnap.com</code> behind Caddy
                  wildcard TLS.
                </p>
              </div>
              <div className="rounded-xl border border-zinc-800 bg-zinc-900/50 p-4">
                <h3 className="text-sm font-semibold text-white">
                  tunnel-cli
                </h3>
                <p className="mt-1.5 text-xs leading-5 text-zinc-400">
                  Picocli CLI compiled to standalone native binaries with
                  GraalVM Native Image via GitHub Actions for macOS, Linux, and
                  Windows.
                </p>
              </div>
              <div className="rounded-xl border border-zinc-800 bg-zinc-900/50 p-4">
                <h3 className="text-sm font-semibold text-white">
                  tunnel-web
                </h3>
                <p className="mt-1.5 text-xs leading-5 text-zinc-400">
                  Next.js App Router dashboard hosted on Vercel at{" "}
                  <code>naptunnel.codingnap.com</code>, integrated with
                  CodingNap accounts.
                </p>
              </div>
            </div>
            <p className="text-sm text-zinc-400">
              Full source code and self-hosting guide are available on{" "}
              <a
                href="https://github.com/nmastepankaj/NapTunnel"
                target="_blank"
                rel="noreferrer"
                className="text-indigo-400 hover:underline"
              >
                GitHub (nmastepankaj/NapTunnel)
              </a>
              .
            </p>
          </section>

          {/* Troubleshooting */}
          <section id="troubleshooting" className="scroll-mt-24 space-y-4 border-t border-zinc-800/80 pt-10">
            <h2 className="flex items-center gap-2.5 text-2xl font-bold text-white">
              <Wrench className="h-5 w-5 text-indigo-400" />
              Troubleshooting
            </h2>
            <div className="space-y-3 text-sm text-zinc-400">
              <div className="rounded-lg border border-zinc-800 bg-zinc-900/40 p-4">
                <p className="font-semibold text-zinc-200">
                  502 Bad Gateway when visiting your tunnel URL
                </p>
                <p className="mt-1">
                  Make sure your local server is actually running and listening
                  on the port you passed to{" "}
                  <code className="text-zinc-200">naptunnel http &lt;port&gt;</code>
                  . If your app binds only to IPv4, pass{" "}
                  <code className="text-zinc-200">--host 127.0.0.1</code>.
                </p>
              </div>
              <div className="rounded-lg border border-zinc-800 bg-zinc-900/40 p-4">
                <p className="font-semibold text-zinc-200">
                  &quot;naptunnel: command not found&quot; after installing
                </p>
                <p className="mt-1">
                  Open a new terminal window so your updated <code>PATH</code>{" "}
                  takes effect (on Linux/macOS, ensure{" "}
                  <code className="text-zinc-200">~/.local/bin</code> is in your{" "}
                  <code>PATH</code>).
                </p>
              </div>
              <div className="rounded-lg border border-zinc-800 bg-zinc-900/40 p-4">
                <p className="font-semibold text-zinc-200">
                  Forgot your password?
                </p>
                <p className="mt-1">
                  Use the{" "}
                  <Link
                    href="/forgot-password"
                    className="text-indigo-400 hover:underline"
                  >
                    Forgot Password
                  </Link>{" "}
                  page to receive a reset link via email from CodingNap.
                </p>
              </div>
            </div>
          </section>
        </main>
      </div>
    </div>
  );
}
