/**
 * A small client for the Google APIs the developer panel's jobs read: Google Play (reviews, Android vitals, the monthly
 * install reports in Cloud Storage) and Google Analytics. All of them are free; they take an OAuth access token that the
 * service account the jobs already run as (GOOGLE_APPLICATION_CREDENTIALS, the FIREBASE_SERVICE_ACCOUNT secret) signs for
 * itself, with the scopes each API asks for. The Admin SDK's own token cannot be used: it only carries Firebase's scopes.
 *
 * What the service account may see is granted outside this code: in Play Console (Users and permissions: the account's
 * e-mail address, with "Reply to reviews" and "View app information" for the app) and in Google Analytics (the property's
 * access management: Viewer); the APIs themselves are switched on in the account's Google Cloud project. Until then the
 * calls answer 401/403, which the jobs turn into a "set this up" card in the panel instead of a failed job (setupHint).
 */
import { createSign } from "node:crypto";
import { readFileSync } from "node:fs";

export const SCOPES = {
  play: "https://www.googleapis.com/auth/androidpublisher",
  vitals: "https://www.googleapis.com/auth/playdeveloperreporting",
  analytics: "https://www.googleapis.com/auth/analytics.readonly",
  storage: "https://www.googleapis.com/auth/devstorage.read_only",
};

export interface ServiceAccount {
  client_email: string;
  private_key: string;
  token_uri?: string;
  project_id?: string;
}

/** The part of the global fetch the client uses; tests hand in their own. */
export type Fetch = (url: string, init?: { method?: string; headers?: Record<string, string>; body?: string }) => Promise<{
  status: number;
  ok: boolean;
  text(): Promise<string>;
  arrayBuffer(): Promise<ArrayBuffer>;
}>;

/** An answer other than 2xx: the HTTP status, Google's reason (PERMISSION_DENIED, SERVICE_DISABLED, ...) and its message. */
export class GoogleError extends Error {
  constructor(readonly status: number, readonly reason: string, message: string) {
    super(message);
    this.name = "GoogleError";
  }
}

/** The service account the jobs run as, or null outside them (a test, a machine without the secret). */
export function serviceAccount(path = process.env.GOOGLE_APPLICATION_CREDENTIALS): ServiceAccount | null {
  if (!path) return null;
  try {
    const sa = JSON.parse(readFileSync(path, "utf8")) as ServiceAccount;
    return sa.client_email && sa.private_key ? sa : null;
  } catch {
    return null;
  }
}

const b64url = (s: string | Buffer): string => Buffer.from(s).toString("base64url");

/** The signed request for an access token (RFC 7523): good for an hour, for these scopes. */
export function jwtAssertion(sa: ServiceAccount, scopes: string[], nowMs: number): string {
  const iat = Math.floor(nowMs / 1000);
  const header = b64url(JSON.stringify({ alg: "RS256", typ: "JWT" }));
  const claims = b64url(JSON.stringify({
    iss: sa.client_email,
    scope: scopes.join(" "),
    aud: sa.token_uri || "https://oauth2.googleapis.com/token",
    iat,
    exp: iat + 3600,
  }));
  const signer = createSign("RSA-SHA256");
  signer.update(`${header}.${claims}`);
  return `${header}.${claims}.${b64url(signer.sign(sa.private_key))}`;
}

/** Google's error body ({error: {code, status, message, errors[{reason}], details[{reason}]}}) → GoogleError. */
export function errorOf(status: number, body: string): GoogleError {
  let reason = "";
  let message = body.slice(0, 300);
  try {
    const e = (JSON.parse(body) as { error?: unknown }).error;
    if (e && typeof e === "object") {
      const o = e as { status?: unknown; message?: unknown; errors?: Array<{ reason?: unknown }>; details?: Array<{ reason?: unknown }> };
      const detail = o.details?.find((d) => typeof d?.reason === "string")?.reason;
      reason = String(detail ?? o.errors?.[0]?.reason ?? o.status ?? "");
      if (typeof o.message === "string") message = o.message;
    } else if (typeof e === "string") {
      // the token endpoint: {error: "invalid_grant", error_description: "..."}
      reason = e;
      const d = (JSON.parse(body) as { error_description?: unknown }).error_description;
      if (typeof d === "string") message = d;
    }
  } catch {
    // not JSON: keep the text
  }
  return new GoogleError(status, reason, message || `HTTP ${status}`);
}

/**
 * Whether an error means "not set up yet" (the API is off, the account was not invited or lacks the permission, the
 * property or bucket is someone else's) rather than a fault worth failing the job for; the panel shows what to do.
 */
export function setupHint(e: unknown): boolean {
  return e instanceof GoogleError && (e.status === 401 || e.status === 403 || (e.status === 400 && /invalid_grant|unauthorized_client/i.test(e.reason)));
}

/** What the jobs need from a client: GoogleClient, or a fake in the tests. */
export interface Api {
  readonly account: { client_email: string };
  json<T = Record<string, unknown>>(method: "GET" | "POST", url: string, body?: unknown): Promise<T>;
  bytes(url: string): Promise<Buffer>;
}

export class GoogleClient implements Api {
  private token: { value: string; until: number } | null = null;

  constructor(
    readonly account: ServiceAccount,
    private readonly scopes: string[],
    private readonly fetchImpl: Fetch = fetch as unknown as Fetch,
    private readonly now: () => number = Date.now,
  ) {}

  /** An access token, fetched once and reused until a minute before it runs out. */
  async accessToken(): Promise<string> {
    if (this.token && this.now() < this.token.until) return this.token.value;
    const assertion = jwtAssertion(this.account, this.scopes, this.now());
    const res = await this.fetchImpl(this.account.token_uri || "https://oauth2.googleapis.com/token", {
      method: "POST",
      headers: { "content-type": "application/x-www-form-urlencoded" },
      body: `grant_type=${encodeURIComponent("urn:ietf:params:oauth:grant-type:jwt-bearer")}&assertion=${assertion}`,
    });
    const text = await res.text();
    if (!res.ok) throw errorOf(res.status, text);
    const t = JSON.parse(text) as { access_token?: string; expires_in?: number };
    if (!t.access_token) throw new GoogleError(res.status, "no_token", "The token endpoint returned no access token");
    this.token = { value: t.access_token, until: this.now() + Math.max(60, (t.expires_in ?? 3600) - 60) * 1000 };
    return this.token.value;
  }

  private async call(method: string, url: string, body?: unknown) {
    const headers: Record<string, string> = { authorization: `Bearer ${await this.accessToken()}` };
    if (body !== undefined) headers["content-type"] = "application/json; charset=utf-8";
    const res = await this.fetchImpl(url, { method, headers, body: body === undefined ? undefined : JSON.stringify(body) });
    if (!res.ok) throw errorOf(res.status, await res.text());
    return res;
  }

  /** A JSON call; an empty answer is {}. */
  async json<T = Record<string, unknown>>(method: "GET" | "POST", url: string, body?: unknown): Promise<T> {
    const text = await (await this.call(method, url, body)).text();
    return (text.trim() ? JSON.parse(text) : {}) as T;
  }

  /** A file's bytes (a Cloud Storage object read with ?alt=media). */
  async bytes(url: string): Promise<Buffer> {
    return Buffer.from(await (await this.call("GET", url)).arrayBuffer());
  }
}

/** The client the jobs use, for these scopes, or null when there is no service account to sign with. */
export function googleClient(scopes: string[], fetchImpl?: Fetch): GoogleClient | null {
  const sa = serviceAccount();
  return sa ? new GoogleClient(sa, scopes, fetchImpl) : null;
}

/** A query string from the parameters that are set. */
export function query(params: Record<string, string | number | undefined | null>): string {
  const parts = Object.entries(params)
    .filter(([, v]) => v !== undefined && v !== null && v !== "")
    .map(([k, v]) => `${encodeURIComponent(k)}=${encodeURIComponent(String(v))}`);
  return parts.length > 0 ? `?${parts.join("&")}` : "";
}

/** A short, readable reason for the panel: the status and Google's own words. */
export function describe(e: unknown): string {
  if (e instanceof GoogleError) return `${e.status}${e.reason ? ` ${e.reason}` : ""}: ${e.message}`.slice(0, 300);
  return String(e instanceof Error ? e.message : e).slice(0, 300);
}
