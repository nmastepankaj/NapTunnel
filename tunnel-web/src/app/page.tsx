import Link from "next/link";
import {
  ArrowRight,
  CheckCircle2,
  Gauge,
  Globe,
  KeyRound,
  Layers,
  ShieldCheck,
  Terminal,
  Zap,
  Download,
} from "lucide-react";
import { Navbar } from "@/components/Navbar";
import { TUNNEL_WS_URL } from "@/lib/api";

export default function HomePage() {
  const jsonLd = {
    "@context": "https://schema.org",
    "@type": "SoftwareApplication",
    name: "NapTunnel",
    applicationCategory: "DeveloperApplication",
    operatingSystem: "macOS, Linux, Windows",
    url: "https://naptunnel.codingnap.com",
    description:
      "Expose localhost to the internet over automatic wildcard HTTPS tunnels (*.tunnel.codingnap.com) using a standalone native CLI.",
    offers: {
      "@type": "Offer",
      price: "0",
      priceCurrency: "USD",
    },
    publisher: {
      "@type": "Organization",
      name: "CodingNap",
      url: "https://codingnap.com",
    },
  };

  return (
    <div className="min-h-screen bg-zinc-950 text-zinc-100">
      <script
        type="application/ld+json"
        dangerouslySetInnerHTML={{ __html: JSON.stringify(jsonLd) }}
      />
      <Navbar />

      {/* Hero */}
      <section className="relative overflow-hidden border-b border-zinc-900">
        <div className="pointer-events-none absolute inset-0 bg-[radial-gradient(ellipse_at_top,_rgba(99,102,241,0.16),_transparent_60%)]" />
        <div className="relative mx-auto max-w-6xl px-4 py-20 sm:px-6 sm:py-28">
          <div className="mx-auto max-w-3xl text-center">
            <div className="mb-6 inline-flex items-center gap-2 rounded-full border border-indigo-500/30 bg-indigo-500/10 px-3.5 py-1 text-xs font-medium text-indigo-300">
              <Zap className="h-3.5 w-3.5" />
              Instant HTTPS tunnels powered by CodingNap
            </div>

            <h1 className="text-4xl font-bold tracking-tight text-white sm:text-6xl">
              Take your{" "}
              <span className="bg-gradient-to-r from-indigo-400 to-cyan-400 bg-clip-text text-transparent">
                localhost
              </span>{" "}
              global in seconds
            </h1>

            <p className="mt-6 text-lg leading-8 text-zinc-400">
              Expose local web apps, APIs, and webhooks over automatic wildcard
              HTTPS (<code className="text-zinc-200">*.tunnel.codingnap.com</code>
              ) with a single CLI command. Sign in with your CodingNap account
              to mint API keys and reserve subdomains.
            </p>

            <div className="mt-9 flex flex-wrap items-center justify-center gap-3">
              <Link
                href="/register"
                className="inline-flex items-center gap-2 rounded-lg bg-indigo-600 px-5 py-2.5 text-sm font-semibold text-white shadow-lg shadow-indigo-600/25 transition hover:bg-indigo-500"
              >
                Create Free Account
                <ArrowRight className="h-4 w-4" />
              </Link>
              <Link
                href="/login"
                className="inline-flex items-center gap-2 rounded-lg border border-zinc-800 bg-zinc-900 px-5 py-2.5 text-sm font-semibold text-zinc-200 transition hover:border-zinc-700 hover:bg-zinc-800"
              >
                Sign In with CodingNap
              </Link>
              <Link
                href="/docs"
                className="inline-flex items-center gap-2 rounded-lg border border-zinc-800/80 px-4 py-2.5 text-sm font-medium text-zinc-300 transition hover:border-zinc-700 hover:text-white"
              >
                <Download className="h-4 w-4" />
                Docs &amp; Install
              </Link>
            </div>
          </div>

          {/* Terminal Demo */}
          <div className="mx-auto mt-14 max-w-3xl overflow-hidden rounded-xl border border-zinc-800 bg-zinc-900/90 shadow-2xl shadow-black/60">
            <div className="flex items-center justify-between border-b border-zinc-800 bg-zinc-900 px-4 py-2.5">
              <div className="flex items-center gap-1.5">
                <span className="h-2.5 w-2.5 rounded-full bg-zinc-700" />
                <span className="h-2.5 w-2.5 rounded-full bg-zinc-700" />
                <span className="h-2.5 w-2.5 rounded-full bg-zinc-700" />
              </div>
              <span className="font-mono text-xs text-zinc-500">
                naptunnel — zsh / powershell
              </span>
              <span className="w-10" />
            </div>
            <div className="space-y-1.5 p-5 font-mono text-xs sm:text-sm">
              <p className="text-zinc-400">
                <span className="text-emerald-400">$</span> naptunnel auth
                nt_live_9f3c... --server {TUNNEL_WS_URL}
              </p>
              <p className="text-zinc-500">
                Saved credentials to ~/.naptunnel/config.properties
              </p>
              <p className="pt-2 text-zinc-400">
                <span className="text-emerald-400">$</span> naptunnel http 3000
                --subdomain myapp
              </p>
              <div className="mt-2 rounded-lg border border-zinc-800 bg-zinc-950/80 p-3.5 text-zinc-300">
                <p className="font-semibold text-indigo-400">
                  NapTunnel — Session Online
                </p>
                <p className="mt-1">
                  Forwarding:{" "}
                  <span className="text-emerald-400">
                    https://myapp.tunnel.codingnap.com
                  </span>{" "}
                  → <span className="text-zinc-200">http://localhost:3000</span>
                </p>
                <p className="mt-2 text-zinc-500">
                  [14:02:11] GET /api/health → 200 (14ms)
                </p>
              </div>
            </div>
          </div>
        </div>
      </section>

      {/* 3-Step Quickstart */}
      <section className="mx-auto max-w-6xl px-4 py-20 sm:px-6">
        <h2 className="text-center text-2xl font-bold tracking-tight text-white sm:text-3xl">
          Up and running in 3 steps
        </h2>
        <div className="mt-12 grid gap-6 md:grid-cols-3">
          <div className="rounded-xl border border-zinc-800 bg-zinc-900/50 p-6">
            <div className="flex h-10 w-10 items-center justify-center rounded-lg bg-indigo-500/15 text-indigo-400">
              <KeyRound className="h-5 w-5" />
            </div>
            <h3 className="mt-4 text-base font-semibold text-white">
              1. Generate an API Key
            </h3>
            <p className="mt-2 text-sm leading-6 text-zinc-400">
              Sign in with your CodingNap account and mint a scoped{" "}
              <code className="text-zinc-200">nt_live_...</code> token from your
              dashboard.
            </p>
          </div>

          <div className="rounded-xl border border-zinc-800 bg-zinc-900/50 p-6">
            <div className="flex h-10 w-10 items-center justify-center rounded-lg bg-cyan-500/15 text-cyan-400">
              <Terminal className="h-5 w-5" />
            </div>
            <h3 className="mt-4 text-base font-semibold text-white">
              2. Install &amp; Authenticate CLI
            </h3>
            <p className="mt-2 text-sm leading-6 text-zinc-400">
              Install the standalone <code className="text-zinc-200">naptunnel</code>{" "}
              binary in one command (macOS, Linux, or Windows — no Java
              required) and run <code className="text-zinc-200">naptunnel auth</code>.
            </p>
          </div>

          <div className="rounded-xl border border-zinc-800 bg-zinc-900/50 p-6">
            <div className="flex h-10 w-10 items-center justify-center rounded-lg bg-emerald-500/15 text-emerald-400">
              <Globe className="h-5 w-5" />
            </div>
            <h3 className="mt-4 text-base font-semibold text-white">
              3. Share Your HTTPS URL
            </h3>
            <p className="mt-2 text-sm leading-6 text-zinc-400">
              Run <code className="text-zinc-200">naptunnel http 3000</code> to
              get an instant TLS-secured public URL and inspect live request
              logs.
            </p>
          </div>
        </div>

        <div className="mt-14 flex flex-col items-center justify-between gap-4 rounded-xl border border-zinc-800 bg-zinc-900/40 px-6 py-5 sm:flex-row">
          <div className="flex items-center gap-3">
            <ShieldCheck className="h-5 w-5 text-emerald-400" />
            <p className="text-sm text-zinc-300">
              Automatic wildcard TLS via Let&apos;s Encrypt &amp; HTTP-to-HTTPS
              redirects out of the box.
            </p>
          </div>
          <Link
            href="/dashboard"
            className="shrink-0 text-sm font-medium text-indigo-400 transition hover:text-indigo-300"
          >
            Open Dashboard →
          </Link>
        </div>
      </section>

      {/* What You Get / Free Account Limits */}
      <section className="border-t border-zinc-900 bg-zinc-900/20">
        <div className="mx-auto max-w-6xl px-4 py-20 sm:px-6">
          <div className="mx-auto max-w-2xl text-center">
            <span className="inline-flex items-center gap-1.5 rounded-full border border-emerald-500/30 bg-emerald-500/10 px-3 py-1 text-xs font-medium text-emerald-300">
              <CheckCircle2 className="h-3.5 w-3.5" />
              Free with your CodingNap account
            </span>
            <h2 className="mt-4 text-2xl font-bold tracking-tight text-white sm:text-3xl">
              What you get with NapTunnel
            </h2>
            <p className="mt-3 text-sm leading-6 text-zinc-400">
              Generous built-in quotas for local development, webhooks, and client
              demos — with configurable per-account limits when you need more.
            </p>
          </div>

          <div className="mt-12 grid gap-5 sm:grid-cols-2 lg:grid-cols-3">
            <div className="rounded-xl border border-zinc-800 bg-zinc-950/70 p-6">
              <div className="flex items-center justify-between">
                <Globe className="h-5 w-5 text-indigo-400" />
                <span className="rounded-full bg-indigo-500/15 px-2.5 py-0.5 font-mono text-xs font-semibold text-indigo-300">
                  10 / account
                </span>
              </div>
              <h3 className="mt-4 text-base font-semibold text-white">
                Reserved Subdomains
              </h3>
              <p className="mt-1.5 text-sm leading-6 text-zinc-400">
                Claim up to <strong className="text-zinc-200">10</strong> persistent{" "}
                <code className="text-zinc-200">*.tunnel.codingnap.com</code>{" "}
                subdomains per account by default, plus unlimited random URLs.
              </p>
            </div>

            <div className="rounded-xl border border-zinc-800 bg-zinc-950/70 p-6">
              <div className="flex items-center justify-between">
                <Layers className="h-5 w-5 text-cyan-400" />
                <span className="rounded-full bg-cyan-500/15 px-2.5 py-0.5 font-mono text-xs font-semibold text-cyan-300">
                  3 / API key
                </span>
              </div>
              <h3 className="mt-4 text-base font-semibold text-white">
                Concurrent Tunnels
              </h3>
              <p className="mt-1.5 text-sm leading-6 text-zinc-400">
                Run up to <strong className="text-zinc-200">3 active tunnels</strong>{" "}
                simultaneously per API key — ideal for forwarding frontend, API,
                and webhook services side-by-side.
              </p>
            </div>

            <div className="rounded-xl border border-zinc-800 bg-zinc-950/70 p-6">
              <div className="flex items-center justify-between">
                <Gauge className="h-5 w-5 text-emerald-400" />
                <span className="rounded-full bg-emerald-500/15 px-2.5 py-0.5 font-mono text-xs font-semibold text-emerald-300">
                  5,000 req/min
                </span>
              </div>
              <h3 className="mt-4 text-base font-semibold text-white">
                High-Throughput Rate Limit
              </h3>
              <p className="mt-1.5 text-sm leading-6 text-zinc-400">
                Up to <strong className="text-zinc-200">5,000 req/min</strong>{" "}
                (burst 500) powered by a distributed Redis token bucket with
                standard <code className="text-zinc-200">X-RateLimit-*</code>{" "}
                headers.
              </p>
            </div>

            <div className="rounded-xl border border-zinc-800 bg-zinc-950/70 p-6">
              <div className="flex items-center justify-between">
                <Zap className="h-5 w-5 text-amber-400" />
                <span className="rounded-full bg-amber-500/15 px-2.5 py-0.5 font-mono text-xs font-semibold text-amber-300">
                  25 MB max
                </span>
              </div>
              <h3 className="mt-4 text-base font-semibold text-white">
                Binary-Safe Streaming
              </h3>
              <p className="mt-1.5 text-sm leading-6 text-zinc-400">
                Stream JSON, HTML, images, and file uploads up to{" "}
                <strong className="text-zinc-200">25 MB</strong> in 64 KB chunks
                over a multiplexed WebSocket connection.
              </p>
            </div>

            <div className="rounded-xl border border-zinc-800 bg-zinc-950/70 p-6">
              <div className="flex items-center justify-between">
                <ShieldCheck className="h-5 w-5 text-emerald-400" />
                <span className="rounded-full bg-zinc-800 px-2.5 py-0.5 font-mono text-xs font-semibold text-zinc-300">
                  Wildcard TLS
                </span>
              </div>
              <h3 className="mt-4 text-base font-semibold text-white">
                Automatic HTTPS &amp; Scoped Keys
              </h3>
              <p className="mt-1.5 text-sm leading-6 text-zinc-400">
                Every tunnel gets instant HTTPS via Let&apos;s Encrypt, SHA-256
                hashed API keys, and instant one-click revocation.
              </p>
            </div>

            <div className="rounded-xl border border-zinc-800 bg-zinc-950/70 p-6">
              <div className="flex items-center justify-between">
                <Terminal className="h-5 w-5 text-indigo-400" />
                <span className="rounded-full bg-zinc-800 px-2.5 py-0.5 font-mono text-xs font-semibold text-zinc-300">
                  7-Day Logs
                </span>
              </div>
              <h3 className="mt-4 text-base font-semibold text-white">
                Native CLI &amp; Paginated Logs
              </h3>
              <p className="mt-1.5 text-sm leading-6 text-zinc-400">
                Standalone zero-Java CLI for macOS, Linux, and Windows plus a
                paginated request log inspector with{" "}
                <strong className="text-zinc-200">7-day automatic retention</strong>.
              </p>
            </div>
          </div>

          <div className="mt-8 text-center">
            <Link
              href="/docs#quotas"
              className="text-sm font-medium text-indigo-400 transition hover:text-indigo-300"
            >
              View full quotas &amp; rate-limit documentation →
            </Link>
          </div>
        </div>
      </section>

      <footer className="border-t border-zinc-900 py-8 text-center text-xs text-zinc-500">
        <div className="flex flex-wrap items-center justify-center gap-4">
          <span>
            NapTunnel · Built by{" "}
            <a
              href="https://codingnap.com"
              target="_blank"
              rel="noreferrer"
              className="text-zinc-400 underline-offset-4 hover:text-zinc-200 hover:underline"
            >
              CodingNap
            </a>
          </span>
          <span>·</span>
          <Link href="/docs" className="text-zinc-400 hover:text-zinc-200">
            Documentation
          </Link>
          <span>·</span>
          <a
            href="https://github.com/nmastepankaj/NapTunnel"
            target="_blank"
            rel="noreferrer"
            className="text-zinc-400 hover:text-zinc-200"
          >
            GitHub
          </a>
        </div>
      </footer>
    </div>
  );
}
