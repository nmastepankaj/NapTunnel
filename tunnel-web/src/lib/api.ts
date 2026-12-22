export const CODINGNAP_API_URL = (
  process.env.NEXT_PUBLIC_CODINGNAP_API_URL || "https://api.codingnap.com"
).replace(/\/+$/, "");

export const TUNNEL_API_URL = (
  process.env.NEXT_PUBLIC_TUNNEL_API_URL || "https://tunnel.codingnap.com"
).replace(/\/+$/, "");

export const TUNNEL_WS_URL = TUNNEL_API_URL.replace(/^http:/, "ws:").replace(
  /^https:/,
  "wss:"
);

export const CLI_RELEASE_URL =
  process.env.NEXT_PUBLIC_CLI_RELEASE_URL ||
  "https://github.com/nmastepankaj/NapTunnel/releases/latest/download/naptunnel-cli.jar";

const ACCESS_TOKEN_KEY = "naptunnel_access_token";
const REFRESH_TOKEN_KEY = "naptunnel_refresh_token";

export class ApiError extends Error {
  status: number;
  constructor(message: string, status: number) {
    super(message);
    this.name = "ApiError";
    this.status = status;
  }
}

export function getAccessToken(): string | null {
  if (typeof window === "undefined") return null;
  return localStorage.getItem(ACCESS_TOKEN_KEY);
}

export function setTokens(access: string, refresh?: string) {
  if (typeof window === "undefined") return;
  localStorage.setItem(ACCESS_TOKEN_KEY, access);
  if (refresh) {
    localStorage.setItem(REFRESH_TOKEN_KEY, refresh);
  }
}

export function clearTokens() {
  if (typeof window === "undefined") return;
  localStorage.removeItem(ACCESS_TOKEN_KEY);
  localStorage.removeItem(REFRESH_TOKEN_KEY);
}

function extractErrorMessage(payload: unknown, fallback: string): string {
  if (!payload || typeof payload !== "object") return fallback;
  const obj = payload as Record<string, unknown>;
  if (typeof obj.msg === "string" && obj.msg.trim()) return obj.msg;
  if (typeof obj.message === "string" && obj.message.trim()) return obj.message;
  if (typeof obj.detail === "string" && obj.detail.trim()) return obj.detail;
  if (typeof obj.error === "string" && obj.error.trim()) return obj.error;
  if (obj.errors && typeof obj.errors === "object") {
    const first = Object.values(obj.errors as Record<string, unknown>)[0];
    if (Array.isArray(first) && typeof first[0] === "string") return first[0];
    if (typeof first === "string") return first;
  }
  return fallback;
}

export async function loginWithCodingNap(
  email: string,
  password: string
): Promise<{ access: string; refresh?: string }> {
  const res = await fetch(`${CODINGNAP_API_URL}/api/reader/account/login`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ email: email.trim(), password }),
  });

  const data = await res.json().catch(() => null);
  if (!res.ok) {
    throw new ApiError(
      extractErrorMessage(data, "Invalid email or password"),
      res.status
    );
  }

  const tokenContainer =
    data && typeof data === "object" && "data" in data && data.data
      ? (data.data as Record<string, unknown>)
      : (data as Record<string, unknown>);

  const access = tokenContainer?.access;
  const refresh = tokenContainer?.refresh;

  if (typeof access !== "string" || !access) {
    throw new ApiError("Login succeeded but no access token was returned.", 500);
  }

  setTokens(access, typeof refresh === "string" ? refresh : undefined);
  return { access, refresh: typeof refresh === "string" ? refresh : undefined };
}

export async function registerWithCodingNap(
  name: string,
  email: string,
  password: string
): Promise<{ message: string }> {
  const res = await fetch(`${CODINGNAP_API_URL}/api/reader/account/register`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({
      name: name.trim(),
      email: email.trim(),
      password,
    }),
  });

  const data = await res.json().catch(() => null);
  if (!res.ok) {
    throw new ApiError(
      extractErrorMessage(data, "Registration failed. Please check your details."),
      res.status
    );
  }

  return {
    message: extractErrorMessage(
      data,
      "Account created! Check your email to verify your CodingNap account, then sign in."
    ),
  };
}

export async function requestPasswordReset(
  email: string
): Promise<{ message: string }> {
  const res = await fetch(
    `${CODINGNAP_API_URL}/api/reader/account/password_reset`,
    {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ email: email.trim() }),
    }
  );

  const data = await res.json().catch(() => null);
  if (!res.ok) {
    throw new ApiError(
      extractErrorMessage(
        data,
        "Could not send password reset email. Please verify your email address."
      ),
      res.status
    );
  }

  return {
    message: extractErrorMessage(
      data,
      "Password reset link sent! Check your inbox and follow the link to reset your password."
    ),
  };
}

async function tunnelFetch<T>(
  path: string,
  options: RequestInit = {}
): Promise<T> {
  const token = getAccessToken();
  if (!token) {
    throw new ApiError("Not authenticated", 401);
  }

  const res = await fetch(`${TUNNEL_API_URL}${path}`, {
    ...options,
    headers: {
      "Content-Type": "application/json",
      Authorization: `Bearer ${token}`,
      ...(options.headers || {}),
    },
  });

  const data = await res.json().catch(() => null);
  if (!res.ok) {
    if (res.status === 401) {
      clearTokens();
    }
    throw new ApiError(
      extractErrorMessage(data, `Request failed (${res.status})`),
      res.status
    );
  }

  return data as T;
}

export interface UserProfile {
  userId: number;
  username: string;
  name: string;
  baseDomain: string;
  maxSubdomains?: number;
  usedSubdomains?: number;
  defaultMaxTunnelsPerKey?: number;
  defaultRateLimitRpm?: number;
  visitorRateLimitRpm?: number;
  maxBodyBytes?: number;
  logRetentionDays?: number;
}

export interface ApiKeySummary {
  id: string;
  name: string;
  keyPrefix: string;
  maxTunnels: number;
  rateLimitRpm?: number;
  active: boolean;
  createdAt: string;
  lastUsedAt: string | null;
}

export interface CreatedApiKey {
  id: string;
  name: string;
  keyPrefix: string;
  apiKey: string;
  maxTunnels: number;
  createdAt: string;
}

export interface SubdomainSummary {
  id: string;
  subdomain: string;
  publicUrl: string;
  apiKeyId: string;
  createdAt: string;
}

export interface TunnelSessionSummary {
  id: string;
  apiKeyId: string;
  subdomain: string;
  publicUrl: string;
  localPort: number;
  clientIp: string | null;
  status: string;
  connectedAt: string;
  disconnectedAt: string | null;
}

export interface RequestLogItem {
  id: number;
  sessionId: string;
  requestId: string;
  method: string;
  path: string;
  statusCode: number | null;
  requestBytes: number;
  responseBytes: number;
  durationMs: number;
  clientIp: string | null;
  createdAt: string;
}

export interface PaginatedLogsResponse {
  items: RequestLogItem[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
  hasNext: boolean;
  hasPrevious: boolean;
}

export function getMe(): Promise<UserProfile> {
  return tunnelFetch<UserProfile>("/_tunnel/api/me");
}

export function listKeys(): Promise<ApiKeySummary[]> {
  return tunnelFetch<ApiKeySummary[]>("/_tunnel/api/keys");
}

export function createKey(name: string): Promise<CreatedApiKey> {
  return tunnelFetch<CreatedApiKey>("/_tunnel/api/keys", {
    method: "POST",
    body: JSON.stringify({ name }),
  });
}

export function revokeKey(id: string): Promise<{ revoked: boolean; id: string }> {
  return tunnelFetch(`/_tunnel/api/keys/${encodeURIComponent(id)}`, {
    method: "DELETE",
  });
}

export function listSubdomains(): Promise<SubdomainSummary[]> {
  return tunnelFetch<SubdomainSummary[]>("/_tunnel/api/subdomains");
}

export function reserveSubdomain(
  subdomain: string,
  apiKeyId: string
): Promise<SubdomainSummary> {
  return tunnelFetch<SubdomainSummary>("/_tunnel/api/subdomains", {
    method: "POST",
    body: JSON.stringify({ subdomain, apiKeyId }),
  });
}

export function releaseSubdomain(
  id: string
): Promise<{ released: boolean; id: string }> {
  return tunnelFetch(`/_tunnel/api/subdomains/${encodeURIComponent(id)}`, {
    method: "DELETE",
  });
}

export function listSessions(): Promise<TunnelSessionSummary[]> {
  return tunnelFetch<TunnelSessionSummary[]>("/_tunnel/api/sessions");
}

export function listSessionLogs(
  sessionId: string,
  page = 0,
  size = 25
): Promise<PaginatedLogsResponse> {
  return tunnelFetch<PaginatedLogsResponse>(
    `/_tunnel/api/sessions/${encodeURIComponent(sessionId)}/logs?page=${page}&size=${size}`
  );
}
