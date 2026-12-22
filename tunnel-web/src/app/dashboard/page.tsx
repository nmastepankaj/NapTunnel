"use client";

import { useRouter } from "next/navigation";
import { FormEvent, useCallback, useEffect, useState } from "react";
import {
  Activity,
  AlertCircle,
  Download,
  ExternalLink,
  Globe,
  KeyRound,
  Loader2,
  Plus,
  RefreshCw,
  Terminal,
  Trash2,
  X,
} from "lucide-react";
import { Navbar } from "@/components/Navbar";
import { CopyButton } from "@/components/CopyButton";
import {
  ApiError,
  ApiKeySummary,
  CLI_RELEASE_URL,
  CreatedApiKey,
  PaginatedLogsResponse,
  SubdomainSummary,
  TUNNEL_WS_URL,
  TunnelSessionSummary,
  UserProfile,
  createKey,
  getAccessToken,
  getMe,
  listKeys,
  listSessionLogs,
  listSessions,
  listSubdomains,
  releaseSubdomain,
  reserveSubdomain,
  revokeKey,
} from "@/lib/api";

type TabId = "keys" | "subdomains" | "tunnels" | "cli";

function formatDate(iso: string | null): string {
  if (!iso) return "—";
  try {
    return new Date(iso).toLocaleString();
  } catch {
    return iso;
  }
}

function statusBadge(status: number | null): string {
  if (!status) return "bg-zinc-800 text-zinc-300";
  if (status < 300) return "bg-emerald-500/15 text-emerald-300";
  if (status < 400) return "bg-cyan-500/15 text-cyan-300";
  if (status < 500) return "bg-amber-500/15 text-amber-300";
  return "bg-red-500/15 text-red-300";
}

export default function DashboardPage() {
  const router = useRouter();
  const [activeTab, setActiveTab] = useState<TabId>("keys");
  const [loading, setLoading] = useState(true);
  const [refreshing, setRefreshing] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const [user, setUser] = useState<UserProfile | null>(null);
  const [keys, setKeys] = useState<ApiKeySummary[]>([]);
  const [subdomains, setSubdomains] = useState<SubdomainSummary[]>([]);
  const [sessions, setSessions] = useState<TunnelSessionSummary[]>([]);

  // Create API key state
  const [newKeyName, setNewKeyName] = useState("");
  const [creatingKey, setCreatingKey] = useState(false);
  const [justCreatedKey, setJustCreatedKey] = useState<CreatedApiKey | null>(
    null
  );

  // Reserve subdomain state
  const [newSubdomain, setNewSubdomain] = useState("");
  const [selectedKeyId, setSelectedKeyId] = useState("");
  const [reservingSubdomain, setReservingSubdomain] = useState(false);

  // Request logs drawer (paginated)
  const [selectedSessionId, setSelectedSessionId] = useState<string | null>(
    null
  );
  const [logsPage, setLogsPage] = useState<PaginatedLogsResponse | null>(null);
  const [logsPageSize, setLogsPageSize] = useState<number>(25);
  const [loadingLogs, setLoadingLogs] = useState(false);

  const loadAll = useCallback(
    async (silent = false) => {
      if (!silent) setLoading(true);
      else setRefreshing(true);
      setError(null);

      try {
        const [meRes, keysRes, subRes, sessRes] = await Promise.all([
          getMe(),
          listKeys(),
          listSubdomains(),
          listSessions(),
        ]);
        setUser(meRes);
        setKeys(keysRes);
        setSubdomains(subRes);
        setSessions(sessRes);

        const activeKeys = keysRes.filter((k) => k.active);
        setSelectedKeyId((prev) =>
          prev && activeKeys.some((k) => k.id === prev)
            ? prev
            : activeKeys[0]?.id || ""
        );
      } catch (err) {
        if (err instanceof ApiError && err.status === 401) {
          router.replace("/login");
          return;
        }
        setError(
          err instanceof Error ? err.message : "Failed to load dashboard data."
        );
      } finally {
        setLoading(false);
        setRefreshing(false);
      }
    },
    [router]
  );

  useEffect(() => {
    if (!getAccessToken()) {
      router.replace("/login");
      return;
    }
    loadAll(false);
  }, [router, loadAll]);

  const handleCreateKey = async (e: FormEvent) => {
    e.preventDefault();
    if (!newKeyName.trim()) return;
    setError(null);
    setCreatingKey(true);
    try {
      const created = await createKey(newKeyName.trim());
      setJustCreatedKey(created);
      setNewKeyName("");
      await loadAll(true);
    } catch (err) {
      setError(err instanceof Error ? err.message : "Failed to create API key");
    } finally {
      setCreatingKey(false);
    }
  };

  const handleRevokeKey = async (id: string, name: string) => {
    if (!confirm(`Revoke API key "${name}"? Active tunnels using it will stop authenticating.`)) {
      return;
    }
    setError(null);
    try {
      await revokeKey(id);
      await loadAll(true);
    } catch (err) {
      setError(err instanceof Error ? err.message : "Failed to revoke API key");
    }
  };

  const handleReserveSubdomain = async (e: FormEvent) => {
    e.preventDefault();
    if (!newSubdomain.trim() || !selectedKeyId) return;
    setError(null);
    setReservingSubdomain(true);
    try {
      await reserveSubdomain(newSubdomain.trim().toLowerCase(), selectedKeyId);
      setNewSubdomain("");
      await loadAll(true);
    } catch (err) {
      setError(
        err instanceof Error ? err.message : "Failed to reserve subdomain"
      );
    } finally {
      setReservingSubdomain(false);
    }
  };

  const handleReleaseSubdomain = async (id: string, sub: string) => {
    if (!confirm(`Release reserved subdomain "${sub}"?`)) return;
    setError(null);
    try {
      await releaseSubdomain(id);
      await loadAll(true);
    } catch (err) {
      setError(
        err instanceof Error ? err.message : "Failed to release subdomain"
      );
    }
  };

  const handleInspectLogs = async (
    sessionId: string,
    page = 0,
    size = logsPageSize
  ) => {
    setSelectedSessionId(sessionId);
    setLoadingLogs(true);
    try {
      const data = await listSessionLogs(sessionId, page, size);
      setLogsPage(data);
    } catch (err) {
      setError(
        err instanceof Error ? err.message : "Failed to load request logs"
      );
    } finally {
      setLoadingLogs(false);
    }
  };

  const activeKeys = keys.filter((k) => k.active);
  const onlineSessions = sessions.filter((s) => s.status === "ACTIVE");
  const baseDomain = user?.baseDomain || "tunnel.codingnap.com";
  const maxSubdomains = user?.maxSubdomains ?? 10;
  const subdomainLimitReached = subdomains.length >= maxSubdomains;
  const subdomainPct = Math.min(100, Math.round((subdomains.length / Math.max(1, maxSubdomains)) * 100));
  const defaultRateLimitRpm = user?.defaultRateLimitRpm ?? 5000;
  const maxBodyMb = Math.round((user?.maxBodyBytes ?? 26214400) / (1024 * 1024));
  const logRetentionDays = user?.logRetentionDays ?? 7;

  if (loading) {
    return (
      <div className="min-h-screen bg-zinc-950 text-zinc-100">
        <Navbar />
        <div className="flex h-[70vh] items-center justify-center">
          <Loader2 className="h-7 w-7 animate-spin text-indigo-400" />
        </div>
      </div>
    );
  }

  return (
    <div className="min-h-screen bg-zinc-950 text-zinc-100">
      <Navbar username={user?.name || user?.username} />

      <main className="mx-auto max-w-6xl px-4 py-8 sm:px-6">
        {/* Header + Stats */}
        <div className="flex flex-col justify-between gap-4 sm:flex-row sm:items-center">
          <div>
            <h1 className="text-2xl font-bold tracking-tight text-white">
              Welcome, {user?.name || user?.username || "Developer"}
            </h1>
            <p className="mt-1 text-sm text-zinc-400">
              Manage your API keys, reserved subdomains, and active tunnels on{" "}
              <code className="text-zinc-200">*.{baseDomain}</code>.
            </p>
          </div>
          <button
            onClick={() => loadAll(true)}
            disabled={refreshing}
            className="inline-flex items-center gap-2 self-start rounded-lg border border-zinc-800 bg-zinc-900 px-3.5 py-2 text-sm font-medium text-zinc-200 transition hover:border-zinc-700 hover:bg-zinc-800 disabled:opacity-50"
          >
            <RefreshCw
              className={`h-4 w-4 ${refreshing ? "animate-spin" : ""}`}
            />
            Refresh
          </button>
        </div>

        {/* Summary Cards */}
        <div className="mt-6 grid grid-cols-1 gap-4 sm:grid-cols-3">
          <div className="rounded-xl border border-zinc-800 bg-zinc-900/50 p-4">
            <p className="text-xs font-medium uppercase tracking-wider text-zinc-400">
              Active API Keys
            </p>
            <p className="mt-1.5 text-2xl font-bold text-white">
              {activeKeys.length}
            </p>
          </div>
          <div className="rounded-xl border border-zinc-800 bg-zinc-900/50 p-4">
            <div className="flex items-center justify-between">
              <p className="text-xs font-medium uppercase tracking-wider text-zinc-400">
                Reserved Subdomains
              </p>
              <span className="font-mono text-xs text-zinc-400">
                {subdomains.length} / {maxSubdomains}
              </span>
            </div>
            <p className="mt-1.5 text-2xl font-bold text-white">
              {subdomains.length}{" "}
              <span className="text-sm font-normal text-zinc-500">
                of {maxSubdomains}
              </span>
            </p>
            <div className="mt-2 h-1.5 w-full overflow-hidden rounded-full bg-zinc-800">
              <div
                className={`h-full rounded-full transition-all ${
                  subdomainLimitReached ? "bg-amber-400" : "bg-indigo-500"
                }`}
                style={{ width: `${subdomainPct}%` }}
              />
            </div>
          </div>
          <div className="rounded-xl border border-zinc-800 bg-zinc-900/50 p-4">
            <p className="text-xs font-medium uppercase tracking-wider text-zinc-400">
              Online Tunnels
            </p>
            <p className="mt-1.5 flex items-center gap-2 text-2xl font-bold text-white">
              {onlineSessions.length}
              {onlineSessions.length > 0 && (
                <span className="h-2.5 w-2.5 rounded-full bg-emerald-400" />
              )}
            </p>
          </div>
        </div>

        {/* Account Quotas Strip */}
        <div className="mt-4 flex flex-wrap items-center gap-x-6 gap-y-2 rounded-xl border border-zinc-800/80 bg-zinc-900/30 px-4 py-3 text-xs text-zinc-400">
          <span className="font-semibold uppercase tracking-wider text-zinc-300">
            Your Account Allowances:
          </span>
          <span>
            <strong className="text-zinc-200">{maxSubdomains}</strong> reserved
            subdomains
          </span>
          <span>
            <strong className="text-zinc-200">
              {user?.defaultMaxTunnelsPerKey ?? 3}
            </strong>{" "}
            concurrent tunnels / key
          </span>
          <span>
            <strong className="text-zinc-200">
              {defaultRateLimitRpm.toLocaleString()}
            </strong>{" "}
            req/min per key
          </span>
          <span>
            <strong className="text-zinc-200">{maxBodyMb} MB</strong> max
            payload
          </span>
          <span>
            <strong className="text-zinc-200">{logRetentionDays}-day</strong>{" "}
            paginated log retention
          </span>
        </div>

        {error && (
          <div className="mt-6 flex items-start justify-between gap-3 rounded-lg border border-red-500/30 bg-red-500/10 p-3.5 text-sm text-red-300">
            <div className="flex items-start gap-2.5">
              <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" />
              <span>{error}</span>
            </div>
            <button
              onClick={() => setError(null)}
              className="text-red-300/70 hover:text-red-200"
            >
              <X className="h-4 w-4" />
            </button>
          </div>
        )}

        {/* Newly Created API Key Reveal Banner */}
        {justCreatedKey && (
          <div className="mt-6 rounded-xl border border-emerald-500/40 bg-emerald-950/30 p-5">
            <div className="flex items-start justify-between gap-4">
              <div>
                <h3 className="text-sm font-semibold text-emerald-300">
                  API Key Created — Copy It Now
                </h3>
                <p className="mt-1 text-xs text-emerald-200/80">
                  This is the only time your plaintext token for{" "}
                  <span className="font-semibold">{justCreatedKey.name}</span>{" "}
                  will be shown.
                </p>
              </div>
              <button
                onClick={() => setJustCreatedKey(null)}
                className="text-emerald-300/70 hover:text-emerald-200"
              >
                <X className="h-4 w-4" />
              </button>
            </div>

            <div className="mt-3 flex flex-wrap items-center justify-between gap-2 rounded-lg border border-emerald-500/30 bg-zinc-950 px-3.5 py-2.5 font-mono text-xs text-emerald-300">
              <span className="break-all">{justCreatedKey.apiKey}</span>
              <CopyButton value={justCreatedKey.apiKey} label="Copy Token" />
            </div>

            <div className="mt-3">
              <p className="text-xs text-zinc-400">
                Authenticate your local CLI in one command:
              </p>
              <div className="mt-1.5 flex flex-wrap items-center justify-between gap-2 rounded-lg border border-zinc-800 bg-zinc-950 px-3.5 py-2.5 font-mono text-xs text-zinc-200">
                <span className="break-all">
                  naptunnel auth {justCreatedKey.apiKey} --server{" "}
                  {TUNNEL_WS_URL}
                </span>
                <CopyButton
                  value={`naptunnel auth ${justCreatedKey.apiKey} --server ${TUNNEL_WS_URL}`}
                  label="Copy Command"
                />
              </div>
            </div>
          </div>
        )}

        {/* Tabs */}
        <div className="mt-8 flex gap-1 overflow-x-auto border-b border-zinc-800">
          {(
            [
              { id: "keys", label: "API Keys", icon: KeyRound },
              { id: "subdomains", label: "Subdomains", icon: Globe },
              { id: "tunnels", label: "Tunnels & Logs", icon: Activity },
              { id: "cli", label: "CLI Setup", icon: Terminal },
            ] as const
          ).map((tab) => {
            const Icon = tab.icon;
            const active = activeTab === tab.id;
            return (
              <button
                key={tab.id}
                onClick={() => setActiveTab(tab.id)}
                className={`inline-flex items-center gap-2 whitespace-nowrap border-b-2 px-4 py-3 text-sm font-medium transition ${
                  active
                    ? "border-indigo-500 text-white"
                    : "border-transparent text-zinc-400 hover:text-zinc-200"
                }`}
              >
                <Icon className="h-4 w-4" />
                {tab.label}
              </button>
            );
          })}
        </div>

        {/* TAB 1: API KEYS */}
        {activeTab === "keys" && (
          <section className="mt-6 space-y-6">
            <form
              onSubmit={handleCreateKey}
              className="flex flex-col gap-3 rounded-xl border border-zinc-800 bg-zinc-900/50 p-4 sm:flex-row sm:items-end"
            >
              <div className="flex-1">
                <label className="block text-xs font-medium uppercase tracking-wider text-zinc-400">
                  New API Key Label
                </label>
                <input
                  type="text"
                  required
                  value={newKeyName}
                  onChange={(e) => setNewKeyName(e.target.value)}
                  placeholder="e.g. MacBook Pro, Work Desktop"
                  className="mt-1.5 w-full rounded-lg border border-zinc-800 bg-zinc-950 px-3.5 py-2 text-sm text-zinc-100 placeholder-zinc-500 outline-none focus:border-indigo-500"
                />
              </div>
              <button
                type="submit"
                disabled={creatingKey}
                className="inline-flex items-center justify-center gap-2 rounded-lg bg-indigo-600 px-4 py-2 text-sm font-semibold text-white transition hover:bg-indigo-500 disabled:opacity-60"
              >
                {creatingKey ? (
                  <Loader2 className="h-4 w-4 animate-spin" />
                ) : (
                  <Plus className="h-4 w-4" />
                )}
                Create Key
              </button>
            </form>

            <div className="overflow-hidden rounded-xl border border-zinc-800 bg-zinc-900/40">
              {keys.length === 0 ? (
                <div className="p-8 text-center text-sm text-zinc-400">
                  No API keys yet. Create one above to authenticate your CLI.
                </div>
              ) : (
                <div className="overflow-x-auto">
                  <table className="w-full text-left text-sm">
                    <thead className="border-b border-zinc-800 bg-zinc-900/80 text-xs uppercase tracking-wider text-zinc-400">
                      <tr>
                        <th className="px-4 py-3">Name</th>
                        <th className="px-4 py-3">Prefix</th>
                        <th className="px-4 py-3">Status</th>
                        <th className="px-4 py-3">Max Tunnels</th>
                        <th className="px-4 py-3">Rate Limit</th>
                        <th className="px-4 py-3">Last Used</th>
                        <th className="px-4 py-3 text-right">Action</th>
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-zinc-800/80">
                      {keys.map((k) => (
                        <tr key={k.id} className="hover:bg-zinc-900/60">
                          <td className="px-4 py-3 font-medium text-zinc-100">
                            {k.name}
                          </td>
                          <td className="px-4 py-3 font-mono text-xs text-zinc-400">
                            {k.keyPrefix}…
                          </td>
                          <td className="px-4 py-3">
                            {k.active ? (
                              <span className="inline-flex items-center rounded-full bg-emerald-500/15 px-2.5 py-0.5 text-xs font-medium text-emerald-300">
                                Active
                              </span>
                            ) : (
                              <span className="inline-flex items-center rounded-full bg-zinc-800 px-2.5 py-0.5 text-xs font-medium text-zinc-400">
                                Revoked
                              </span>
                            )}
                          </td>
                          <td className="px-4 py-3 text-zinc-300">
                            {k.maxTunnels}
                          </td>
                          <td className="px-4 py-3 font-mono text-xs text-zinc-300">
                            {k.rateLimitRpm ?? defaultRateLimitRpm} rpm
                          </td>
                          <td className="px-4 py-3 text-xs text-zinc-400">
                            {formatDate(k.lastUsedAt)}
                          </td>
                          <td className="px-4 py-3 text-right">
                            {k.active && (
                              <button
                                onClick={() => handleRevokeKey(k.id, k.name)}
                                className="inline-flex items-center gap-1 rounded-md px-2.5 py-1 text-xs font-medium text-red-400 transition hover:bg-red-500/10 hover:text-red-300"
                              >
                                <Trash2 className="h-3.5 w-3.5" />
                                Revoke
                              </button>
                            )}
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              )}
            </div>
          </section>
        )}

        {/* TAB 2: SUBDOMAINS */}
        {activeTab === "subdomains" && (
          <section className="mt-6 space-y-6">
            <div className="flex flex-wrap items-center justify-between gap-2 rounded-xl border border-zinc-800 bg-zinc-900/40 px-4 py-3 text-xs">
              <span className="text-zinc-400">
                Account subdomain quota:{" "}
                <strong className="text-zinc-100">
                  {subdomains.length} / {maxSubdomains}
                </strong>{" "}
                reserved
              </span>
              {subdomainLimitReached ? (
                <span className="font-medium text-amber-300">
                  Quota reached — release an existing subdomain to reserve a new
                  one.
                </span>
              ) : (
                <span className="text-zinc-500">
                  {maxSubdomains - subdomains.length} remaining on your account
                </span>
              )}
            </div>

            <form
              onSubmit={handleReserveSubdomain}
              className="grid gap-3 rounded-xl border border-zinc-800 bg-zinc-900/50 p-4 sm:grid-cols-12 sm:items-end"
            >
              <div className="sm:col-span-5">
                <label className="block text-xs font-medium uppercase tracking-wider text-zinc-400">
                  Subdomain
                </label>
                <div className="mt-1.5 flex items-center rounded-lg border border-zinc-800 bg-zinc-950 focus-within:border-indigo-500">
                  <input
                    type="text"
                    required
                    value={newSubdomain}
                    onChange={(e) => setNewSubdomain(e.target.value)}
                    placeholder="myapp"
                    className="w-full bg-transparent px-3.5 py-2 text-sm text-zinc-100 placeholder-zinc-500 outline-none"
                  />
                  <span className="shrink-0 pr-3 font-mono text-xs text-zinc-500">
                    .{baseDomain}
                  </span>
                </div>
              </div>

              <div className="sm:col-span-4">
                <label className="block text-xs font-medium uppercase tracking-wider text-zinc-400">
                  Bound API Key
                </label>
                <select
                  value={selectedKeyId}
                  onChange={(e) => setSelectedKeyId(e.target.value)}
                  disabled={activeKeys.length === 0}
                  className="mt-1.5 w-full rounded-lg border border-zinc-800 bg-zinc-950 px-3 py-2 text-sm text-zinc-100 outline-none focus:border-indigo-500 disabled:opacity-50"
                >
                  {activeKeys.length === 0 ? (
                    <option value="">Create an API key first</option>
                  ) : (
                    activeKeys.map((k) => (
                      <option key={k.id} value={k.id}>
                        {k.name} ({k.keyPrefix}…)
                      </option>
                    ))
                  )}
                </select>
              </div>

              <div className="sm:col-span-3">
                <button
                  type="submit"
                  disabled={
                    reservingSubdomain ||
                    activeKeys.length === 0 ||
                    subdomainLimitReached
                  }
                  className="inline-flex w-full items-center justify-center gap-2 rounded-lg bg-indigo-600 px-4 py-2 text-sm font-semibold text-white transition hover:bg-indigo-500 disabled:cursor-not-allowed disabled:opacity-60"
                >
                  {reservingSubdomain ? (
                    <Loader2 className="h-4 w-4 animate-spin" />
                  ) : (
                    <Plus className="h-4 w-4" />
                  )}
                  Reserve
                </button>
              </div>
            </form>

            <div className="overflow-hidden rounded-xl border border-zinc-800 bg-zinc-900/40">
              {subdomains.length === 0 ? (
                <div className="p-8 text-center text-sm text-zinc-400">
                  No reserved subdomains yet. Reserve one above to lock a custom
                  URL to your API key.
                </div>
              ) : (
                <div className="overflow-x-auto">
                  <table className="w-full text-left text-sm">
                    <thead className="border-b border-zinc-800 bg-zinc-900/80 text-xs uppercase tracking-wider text-zinc-400">
                      <tr>
                        <th className="px-4 py-3">Public URL</th>
                        <th className="px-4 py-3">CLI Flag</th>
                        <th className="px-4 py-3">Created</th>
                        <th className="px-4 py-3 text-right">Action</th>
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-zinc-800/80">
                      {subdomains.map((s) => (
                        <tr key={s.id} className="hover:bg-zinc-900/60">
                          <td className="px-4 py-3 font-mono text-xs text-indigo-300">
                            <a
                              href={s.publicUrl}
                              target="_blank"
                              rel="noreferrer"
                              className="inline-flex items-center gap-1.5 hover:underline"
                            >
                              {s.publicUrl}
                              <ExternalLink className="h-3 w-3" />
                            </a>
                          </td>
                          <td className="px-4 py-3 font-mono text-xs text-zinc-300">
                            --subdomain {s.subdomain}
                          </td>
                          <td className="px-4 py-3 text-xs text-zinc-400">
                            {formatDate(s.createdAt)}
                          </td>
                          <td className="px-4 py-3 text-right">
                            <button
                              onClick={() =>
                                handleReleaseSubdomain(s.id, s.subdomain)
                              }
                              className="inline-flex items-center gap-1 rounded-md px-2.5 py-1 text-xs font-medium text-red-400 transition hover:bg-red-500/10 hover:text-red-300"
                            >
                              <Trash2 className="h-3.5 w-3.5" />
                              Release
                            </button>
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              )}
            </div>
          </section>
        )}

        {/* TAB 3: TUNNELS & LOGS */}
        {activeTab === "tunnels" && (
          <section className="mt-6 space-y-6">
            <div className="overflow-hidden rounded-xl border border-zinc-800 bg-zinc-900/40">
              {sessions.length === 0 ? (
                <div className="p-8 text-center text-sm text-zinc-400">
                  No tunnel sessions recorded yet. Run{" "}
                  <code className="text-zinc-200">naptunnel http 3000</code> in
                  your terminal to start one.
                </div>
              ) : (
                <div className="overflow-x-auto">
                  <table className="w-full text-left text-sm">
                    <thead className="border-b border-zinc-800 bg-zinc-900/80 text-xs uppercase tracking-wider text-zinc-400">
                      <tr>
                        <th className="px-4 py-3">Status</th>
                        <th className="px-4 py-3">Public URL</th>
                        <th className="px-4 py-3">Local Port</th>
                        <th className="px-4 py-3">Connected</th>
                        <th className="px-4 py-3 text-right">Logs</th>
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-zinc-800/80">
                      {sessions.map((s) => (
                        <tr
                          key={s.id}
                          className={`hover:bg-zinc-900/60 ${
                            selectedSessionId === s.id ? "bg-zinc-900/80" : ""
                          }`}
                        >
                          <td className="px-4 py-3">
                            {s.status === "ACTIVE" ? (
                              <span className="inline-flex items-center gap-1.5 rounded-full bg-emerald-500/15 px-2.5 py-0.5 text-xs font-medium text-emerald-300">
                                <span className="h-1.5 w-1.5 rounded-full bg-emerald-400" />
                                Online
                              </span>
                            ) : (
                              <span className="inline-flex items-center rounded-full bg-zinc-800 px-2.5 py-0.5 text-xs font-medium text-zinc-400">
                                {s.status}
                              </span>
                            )}
                          </td>
                          <td className="px-4 py-3 font-mono text-xs text-indigo-300">
                            <a
                              href={s.publicUrl}
                              target="_blank"
                              rel="noreferrer"
                              className="inline-flex items-center gap-1.5 hover:underline"
                            >
                              {s.publicUrl}
                              <ExternalLink className="h-3 w-3" />
                            </a>
                          </td>
                          <td className="px-4 py-3 font-mono text-xs text-zinc-300">
                            localhost:{s.localPort}
                          </td>
                          <td className="px-4 py-3 text-xs text-zinc-400">
                            {formatDate(s.connectedAt)}
                          </td>
                          <td className="px-4 py-3 text-right">
                            <button
                              onClick={() => handleInspectLogs(s.id)}
                              className="rounded-md border border-zinc-700 bg-zinc-800 px-2.5 py-1 text-xs font-medium text-zinc-200 transition hover:bg-zinc-700"
                            >
                              Inspect Logs
                            </button>
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              )}
            </div>

            {selectedSessionId && (
              <div className="rounded-xl border border-zinc-800 bg-zinc-900/60 p-5">
                <div className="flex flex-wrap items-center justify-between gap-3">
                  <div>
                    <h3 className="text-sm font-semibold text-white">
                      Request Logs for Session{" "}
                      <span className="font-mono text-xs text-zinc-400">
                        {selectedSessionId.slice(0, 8)}…
                      </span>
                    </h3>
                    <p className="mt-0.5 text-xs text-zinc-500">
                      {logsPage
                        ? `${logsPage.totalElements.toLocaleString()} total request${
                            logsPage.totalElements === 1 ? "" : "s"
                          } · logs retained for ${logRetentionDays} days`
                        : `Logs retained for ${logRetentionDays} days`}
                    </p>
                  </div>
                  <div className="flex items-center gap-2">
                    <select
                      aria-label="Logs per page"
                      value={logsPageSize}
                      onChange={(e) => {
                        const nextSize = Number(e.target.value);
                        setLogsPageSize(nextSize);
                        handleInspectLogs(selectedSessionId, 0, nextSize);
                      }}
                      className="rounded-md border border-zinc-700 bg-zinc-900 px-2 py-1 text-xs text-zinc-300 outline-none"
                    >
                      <option value={25}>25 / page</option>
                      <option value={50}>50 / page</option>
                      <option value={100}>100 / page</option>
                    </select>
                    <button
                      onClick={() =>
                        handleInspectLogs(
                          selectedSessionId,
                          logsPage?.page ?? 0,
                          logsPageSize
                        )
                      }
                      className="rounded-md border border-zinc-700 px-2.5 py-1 text-xs text-zinc-300 hover:bg-zinc-800"
                    >
                      Reload
                    </button>
                    <button
                      onClick={() => {
                        setSelectedSessionId(null);
                        setLogsPage(null);
                      }}
                      className="text-zinc-400 hover:text-zinc-200"
                    >
                      <X className="h-4 w-4" />
                    </button>
                  </div>
                </div>

                {loadingLogs ? (
                  <div className="flex justify-center py-8">
                    <Loader2 className="h-5 w-5 animate-spin text-indigo-400" />
                  </div>
                ) : !logsPage || logsPage.items.length === 0 ? (
                  <p className="py-6 text-center text-sm text-zinc-400">
                    No HTTP requests recorded for this session yet.
                  </p>
                ) : (
                  <>
                    <div className="mt-4 overflow-x-auto">
                      <table className="w-full text-left font-mono text-xs">
                        <thead className="border-b border-zinc-800 text-zinc-400">
                          <tr>
                            <th className="py-2 pr-4">Method</th>
                            <th className="py-2 pr-4">Path</th>
                            <th className="py-2 pr-4">Status</th>
                            <th className="py-2 pr-4">Latency</th>
                            <th className="py-2 pr-4">Time</th>
                          </tr>
                        </thead>
                        <tbody className="divide-y divide-zinc-800/70">
                          {logsPage.items.map((log) => (
                            <tr key={log.id}>
                              <td className="py-2 pr-4 font-semibold text-zinc-200">
                                {log.method}
                              </td>
                              <td className="max-w-md truncate py-2 pr-4 text-zinc-300">
                                {log.path}
                              </td>
                              <td className="py-2 pr-4">
                                <span
                                  className={`rounded px-1.5 py-0.5 ${statusBadge(
                                    log.statusCode
                                  )}`}
                                >
                                  {log.statusCode ?? "ERR"}
                                </span>
                              </td>
                              <td className="py-2 pr-4 text-zinc-400">
                                {log.durationMs}ms
                              </td>
                              <td className="py-2 pr-4 text-zinc-500">
                                {formatDate(log.createdAt)}
                              </td>
                            </tr>
                          ))}
                        </tbody>
                      </table>
                    </div>

                    {logsPage.totalPages > 1 && (
                      <div className="mt-4 flex items-center justify-between border-t border-zinc-800 pt-3 text-xs text-zinc-400">
                        <span>
                          Page{" "}
                          <strong className="text-zinc-200">
                            {logsPage.page + 1}
                          </strong>{" "}
                          of{" "}
                          <strong className="text-zinc-200">
                            {logsPage.totalPages}
                          </strong>
                        </span>
                        <div className="flex items-center gap-2">
                          <button
                            disabled={!logsPage.hasPrevious || loadingLogs}
                            onClick={() =>
                              handleInspectLogs(
                                selectedSessionId,
                                logsPage.page - 1,
                                logsPageSize
                              )
                            }
                            className="rounded-md border border-zinc-700 bg-zinc-900 px-3 py-1 text-zinc-200 transition hover:bg-zinc-800 disabled:cursor-not-allowed disabled:opacity-40"
                          >
                            Previous
                          </button>
                          <button
                            disabled={!logsPage.hasNext || loadingLogs}
                            onClick={() =>
                              handleInspectLogs(
                                selectedSessionId,
                                logsPage.page + 1,
                                logsPageSize
                              )
                            }
                            className="rounded-md border border-zinc-700 bg-zinc-900 px-3 py-1 text-zinc-200 transition hover:bg-zinc-800 disabled:cursor-not-allowed disabled:opacity-40"
                          >
                            Next
                          </button>
                        </div>
                      </div>
                    )}
                  </>
                )}
              </div>
            )}
          </section>
        )}

        {/* TAB 4: CLI SETUP */}
        {activeTab === "cli" && (
          <section className="mt-6 space-y-6">
            <div className="rounded-xl border border-zinc-800 bg-zinc-900/50 p-6">
              <div className="flex flex-col justify-between gap-4 sm:flex-row sm:items-center">
                <div>
                  <h2 className="text-base font-semibold text-white">
                    Install NapTunnel CLI
                  </h2>
                  <p className="mt-1 text-sm text-zinc-400">
                    Standalone native binaries for macOS, Linux, and Windows —
                    no Java installation required.
                  </p>
                </div>
                <a
                  href="https://github.com/nmastepankaj/NapTunnel/releases/latest"
                  target="_blank"
                  rel="noreferrer"
                  className="inline-flex items-center gap-2 self-start rounded-lg border border-zinc-700 bg-zinc-800 px-4 py-2 text-sm font-medium text-zinc-200 transition hover:bg-zinc-700"
                >
                  <Download className="h-4 w-4" />
                  All Releases
                </a>
              </div>

              <div className="mt-6 space-y-5">
                <div>
                  <div className="flex items-center justify-between">
                    <span className="text-xs font-medium uppercase tracking-wider text-zinc-400">
                      macOS / Linux (One-line install)
                    </span>
                    <CopyButton
                      value="curl -fsSL https://naptunnel.codingnap.com/install.sh | sh"
                      label="Copy"
                    />
                  </div>
                  <pre className="mt-1.5 overflow-x-auto rounded-lg border border-zinc-800 bg-zinc-950 p-3.5 font-mono text-xs text-emerald-300">
                    curl -fsSL https://naptunnel.codingnap.com/install.sh | sh
                  </pre>
                </div>

                <div>
                  <div className="flex items-center justify-between">
                    <span className="text-xs font-medium uppercase tracking-wider text-zinc-400">
                      Windows PowerShell (One-line install)
                    </span>
                    <CopyButton
                      value="irm https://naptunnel.codingnap.com/install.ps1 | iex"
                      label="Copy"
                    />
                  </div>
                  <pre className="mt-1.5 overflow-x-auto rounded-lg border border-zinc-800 bg-zinc-950 p-3.5 font-mono text-xs text-cyan-300">
                    irm https://naptunnel.codingnap.com/install.ps1 | iex
                  </pre>
                </div>

                <div>
                  <div className="flex items-center justify-between">
                    <span className="text-xs font-medium uppercase tracking-wider text-zinc-400">
                      1. Authenticate (using a key from the API Keys tab)
                    </span>
                    <CopyButton
                      value={`naptunnel auth <YOUR_API_KEY> --server ${TUNNEL_WS_URL}`}
                      label="Copy"
                    />
                  </div>
                  <pre className="mt-1.5 overflow-x-auto rounded-lg border border-zinc-800 bg-zinc-950 p-3.5 font-mono text-xs text-zinc-200">
                    {`naptunnel auth <YOUR_API_KEY> --server ${TUNNEL_WS_URL}`}
                  </pre>
                </div>

                <div>
                  <div className="flex items-center justify-between">
                    <span className="text-xs font-medium uppercase tracking-wider text-zinc-400">
                      2. Expose a local port
                    </span>
                    <CopyButton value="naptunnel http 3000" label="Copy" />
                  </div>
                  <pre className="mt-1.5 overflow-x-auto rounded-lg border border-zinc-800 bg-zinc-950 p-3.5 font-mono text-xs text-zinc-200">
                    {`# Random subdomain\nnaptunnel http 3000\n\n# Or with a reserved subdomain\nnaptunnel http 3000 --subdomain myapp`}
                  </pre>
                </div>

                <p className="text-xs text-zinc-500">
                  Need the universal JAR instead (e.g. Linux ARM64)?{" "}
                  <a
                    href={CLI_RELEASE_URL}
                    className="text-indigo-400 underline underline-offset-4 hover:text-indigo-300"
                  >
                    Download naptunnel-cli.jar
                  </a>{" "}
                  (requires Java 21+).
                </p>
              </div>
            </div>
          </section>
        )}
      </main>
    </div>
  );
}
