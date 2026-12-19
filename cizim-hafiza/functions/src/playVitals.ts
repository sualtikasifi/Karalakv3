/**
 * Android vitals from Google Play (the Play Developer Reporting API), nightly: the crash and ANR rates of the last 30 days
 * against Google's own limits, and the crashes and freezes that hit the most players this week. The worst of them that
 * hit more than one player become a GitHub issue each (once: vitals/summary.filed remembers them), with what Play knows
 * about it and a link to it in Play Console, so they land in the same list as every other bug.
 *
 * The limits are Google's "bad behaviour" thresholds: above 1.09% of daily users seeing a crash, or 0.47% an ANR, over 28
 * days, Play shows a warning on the store listing and can rank the app lower. Going over one is a phone alert.
 *
 * Free; the service account needs "View app information" in Play Console and the API switched on (see google.ts). The
 * issues are opened with the workflow's own GITHUB_TOKEN (issues: write); playMeta/settings.fileIssues switches that off.
 */
import { logger } from "firebase-functions";
import * as admin from "firebase-admin";
import { Api, GoogleError, SCOPES, describe, googleClient, query, setupHint } from "./google";
import { PACKAGE, SETTINGS } from "./playReviews";

type Db = admin.firestore.Firestore;

export const VITALS = "vitals/summary";
/** Google's bad-behaviour thresholds: user-perceived crash and ANR rates over 28 days. */
export const CRASH_LIMIT = 0.0109;
export const ANR_LIMIT = 0.0047;
/** An issue is worth a GitHub issue from this many players, or this many reports. */
export const FILE_USERS = 2;
export const FILE_REPORTS = 5;
/** Issues opened per run at most: a bad release should not open twenty. */
export const MAX_FILED = 2;
const DAYS = 30;
const LA = "America/Los_Angeles";
const BASE = `https://playdeveloperreporting.googleapis.com/v1beta1/apps/${PACKAGE}`;
const HOUR = 3_600_000;

const num = (v: unknown): number | null => {
  const n = typeof v === "string" && v.trim() !== "" ? Number(v) : v;
  return typeof n === "number" && Number.isFinite(n) ? n : null;
};
const str = (v: unknown): string => (typeof v === "string" ? v : "");
const clip = (s: string, n: number): string => (s.length > n ? s.slice(0, n - 1) + "…" : s);

export interface Ymd { year: number; month: number; day: number }

export const ymd = (d: Ymd): string => `${d.year}-${String(d.month).padStart(2, "0")}-${String(d.day).padStart(2, "0")}`;

export function shift(d: Ymd, days: number): Ymd {
  const t = new Date(Date.UTC(d.year, d.month - 1, d.day + days));
  return { year: t.getUTCFullYear(), month: t.getUTCMonth() + 1, day: t.getUTCDate() };
}

/** Pure: the last day the daily figures reach (exclusive), from a metric set's freshness; null when it does not say. */
export function latestDaily(metricSet: unknown): Ymd | null {
  const f = ((metricSet ?? {}) as { freshnessInfo?: { freshnesses?: unknown[] } }).freshnessInfo?.freshnesses ?? [];
  for (const x of f as Array<Record<string, unknown>>) {
    if (x?.aggregationPeriod !== "DAILY") continue;
    const t = (x.latestEndTime ?? {}) as Record<string, unknown>;
    const year = num(t.year), month = num(t.month), day = num(t.day);
    if (year && month && day) return { year, month, day };
  }
  return null;
}

/** Pure: a daily timeline of [days] days ending (exclusive) at [end], in the only time zone Play's daily figures come in. */
export function timeline(end: Ymd, days: number) {
  const zone = { timeZone: { id: LA } };
  return { aggregationPeriod: "DAILY", startTime: { ...shift(end, -days), ...zone }, endTime: { ...end, ...zone } };
}

export interface RateDay {
  d: string;
  /** Share of daily users who had a crash (an ANR), any kind; and those they saw (the foreground ones, which count). */
  rate: number | null;
  perceived: number | null;
  /** The 28-day user-weighted perceived rate up to that day: what Google compares with its limit. */
  perceived28: number | null;
  users: number | null;
}

/** Pure: Play's rows (one a day: startTime, metrics[{metric, decimalValue{value}}]) → days in order. */
export function parseRows(rows: unknown, kind: "crash" | "anr"): RateDay[] {
  const k = kind === "crash" ? "Crash" : "Anr";
  const out: RateDay[] = [];
  for (const row of (Array.isArray(rows) ? rows : []) as Array<Record<string, unknown>>) {
    const t = (row?.startTime ?? {}) as Record<string, unknown>;
    const year = num(t.year), month = num(t.month), day = num(t.day);
    if (!year || !month || !day) continue;
    const m: Record<string, number | null> = {};
    for (const v of (Array.isArray(row.metrics) ? row.metrics : []) as Array<Record<string, unknown>>) {
      const dec = (v?.decimalValue ?? {}) as Record<string, unknown>;
      m[str(v?.metric)] = num(dec.value);
    }
    out.push({
      d: ymd({ year, month, day }),
      rate: m[`${kind}Rate`] ?? null,
      perceived: m[`userPerceived${k}Rate`] ?? null,
      perceived28: m[`userPerceived${k}Rate28dUserWeighted`] ?? null,
      users: m.distinctUsers ?? null,
    });
  }
  return out.sort((a, b) => (a.d < b.d ? -1 : 1));
}

/** Pure: the rate to hold against Google's limit: the last 28-day figure, else the user-weighted mean of the last 28 days. */
export function latestRate(days: RateDay[]): number | null {
  for (let i = days.length - 1; i >= 0; i--) if (days[i].perceived28 !== null) return days[i].perceived28;
  const window = days.slice(-28).filter((d) => d.perceived !== null);
  if (window.length === 0) return null;
  const users = window.reduce((s, d) => s + (d.users ?? 0), 0);
  if (users <= 0) return window.reduce((s, d) => s + (d.perceived ?? 0), 0) / window.length;
  return window.reduce((s, d) => s + (d.perceived ?? 0) * (d.users ?? 0), 0) / users;
}

async function rates(api: Api, kind: "crash" | "anr", now: number): Promise<{ days: RateDay[]; latest: number | null; end: string }> {
  const set = kind === "crash" ? "crashRateMetricSet" : "anrRateMetricSet";
  const k = kind === "crash" ? "Crash" : "Anr";
  const today = new Date(now);
  const end = latestDaily(await api.json("GET", `${BASE}/${set}`))
    // without a freshness: two days back is always available
    ?? shift({ year: today.getUTCFullYear(), month: today.getUTCMonth() + 1, day: today.getUTCDate() }, -2);
  const body = (metrics: string[]) => ({ timelineSpec: timeline(end, DAYS), metrics, pageSize: 100 });
  let res: { rows?: unknown[] };
  try {
    res = await api.json("POST", `${BASE}/${set}:query`, body([`${kind}Rate`, `userPerceived${k}Rate`, `userPerceived${k}Rate28dUserWeighted`, "distinctUsers"]));
  } catch (e) {
    // the 28-day metric is the newest name: without it, the mean of the days is the fallback
    if (!(e instanceof GoogleError) || e.status !== 400) throw e;
    res = await api.json("POST", `${BASE}/${set}:query`, body([`${kind}Rate`, `userPerceived${k}Rate`, "distinctUsers"]));
  }
  const days = parseRows(res.rows, kind);
  return { days, latest: latestRate(days), end: ymd(end) };
}

export interface VitalIssue {
  id: string;
  type: "CRASH" | "ANR" | "OTHER";
  cause: string;
  location: string;
  reports: number;
  users: number;
  lastAt: number;
  firstVersion: string;
  lastVersion: string;
  apiLevels: string;
  uri: string;
  /** The GitHub issue opened for it, if one was. */
  filed?: number;
}

/** Pure: one of Play's error issues. */
export function parseIssue(raw: unknown): VitalIssue | null {
  const r = (raw ?? {}) as Record<string, unknown>;
  const name = str(r.name);
  if (!name) return null;
  const type = str(r.type);
  const code = (v: unknown) => str(((v ?? {}) as Record<string, unknown>).versionCode);
  const api = (v: unknown) => str(((v ?? {}) as Record<string, unknown>).apiLevel);
  const first = api(r.firstOsVersion), last = api(r.lastOsVersion);
  return {
    id: name.split("/").pop() ?? name,
    type: type === "CRASH" ? "CRASH" : type === "APPLICATION_NOT_RESPONDING" || type === "ANR" ? "ANR" : "OTHER",
    cause: clip(str(r.cause), 300),
    location: clip(str(r.location), 300),
    reports: num(r.errorReportCount) ?? 0,
    users: num(r.distinctUsers) ?? 0,
    lastAt: Date.parse(str(r.lastErrorReportTime)) || 0,
    firstVersion: code(r.firstAppVersion),
    lastVersion: code(r.lastAppVersion),
    apiLevels: first && last && first !== last ? `${first}–${last}` : first || last,
    uri: str(r.issueUri),
  };
}

/** The search's time window as Play's dotted query parameters: whole hours, UTC. */
export function intervalParams(now: number, days: number): Record<string, number | string> {
  const end = new Date(Math.floor(now / HOUR) * HOUR);
  const start = new Date(end.getTime() - days * 24 * HOUR);
  const out: Record<string, number | string> = {};
  for (const [k, t] of [["startTime", start], ["endTime", end]] as const) {
    out[`interval.${k}.year`] = t.getUTCFullYear();
    out[`interval.${k}.month`] = t.getUTCMonth() + 1;
    out[`interval.${k}.day`] = t.getUTCDate();
    out[`interval.${k}.hours`] = t.getUTCHours();
    out[`interval.${k}.timeZone.id`] = "UTC";
  }
  return out;
}

async function issues(api: Api, now: number): Promise<{ list: VitalIssue[]; window: "7d" | "24h" }> {
  const search = async (type: string, interval: Record<string, number | string>) => {
    const res = await api.json<{ errorIssues?: unknown[] }>("GET", `${BASE}/errorIssues:search${query({
      filter: `errorIssueType = ${type}`,
      orderBy: "errorReportCount desc",
      pageSize: 10,
      ...interval,
    })}`);
    return (res.errorIssues ?? []).map(parseIssue).filter((i): i is VitalIssue => i !== null);
  };
  let window: "7d" | "24h" = "7d";
  let found: VitalIssue[][];
  try {
    found = await Promise.all([search("CRASH", intervalParams(now, 7)), search("ANR", intervalParams(now, 7))]);
  } catch (e) {
    // a window Play does not take (its errors lag a few hours): its default, the last day, still says what is burning
    if (!(e instanceof GoogleError) || e.status !== 400) throw e;
    window = "24h";
    found = await Promise.all([search("CRASH", {}), search("ANR", {})]);
  }
  const list = found.flat().sort((a, b) => b.reports - a.reports || b.users - a.users).slice(0, 10);
  return { list, window };
}

// ---------------------------------------------------------------- GitHub

export type FileIssue = (title: string, body: string) => Promise<{ number: number; url: string }>;

/** Opens issues with the workflow's token, or null outside a workflow run. */
export function githubIssues(env = process.env, fetchImpl: typeof fetch = fetch): FileIssue | null {
  const token = env.GITHUB_TOKEN, repo = env.GITHUB_REPOSITORY;
  if (!token || !repo) return null;
  return async (title, body) => {
    const res = await fetchImpl(`https://api.github.com/repos/${repo}/issues`, {
      method: "POST",
      headers: {
        authorization: `Bearer ${token}`,
        accept: "application/vnd.github+json",
        "x-github-api-version": "2022-11-28",
        "user-agent": "karalak-play-vitals",
        "content-type": "application/json",
      },
      body: JSON.stringify({ title, body, labels: ["play-vitals"] }),
    });
    const text = await res.text();
    if (!res.ok) throw new Error(`GitHub ${res.status}: ${text.slice(0, 200)}`);
    const j = JSON.parse(text) as { number?: number; html_url?: string };
    return { number: j.number ?? 0, url: j.html_url ?? "" };
  };
}

export const worthFiling = (i: VitalIssue): boolean => i.type !== "OTHER" && (i.users >= FILE_USERS || i.reports >= FILE_REPORTS);

export function issueTitle(i: VitalIssue): string {
  const what = i.type === "ANR" ? "donma (ANR)" : "çökme";
  return clip(`Play ${what}: ${i.cause || "nedeni bilinmiyor"}${i.location ? ` · ${i.location}` : ""}`, 200);
}

/** Pure: the issue's text. The repository is public: what Play knows about the fault, nothing about who hit it. */
export function issueBody(i: VitalIssue, window: string): string {
  const rows = [
    ["Tür", i.type === "ANR" ? "ANR (uygulama yanıt vermiyor)" : "Çökme"],
    ["Neden", i.cause ? `\`${i.cause}\`` : "—"],
    ["Yer", i.location ? `\`${i.location}\`` : "—"],
    [`Rapor (${window === "7d" ? "son 7 gün" : "son 24 saat"})`, `${i.reports}`],
    ["Etkilenen oyuncu", `${i.users}`],
    ["Sürüm kodu", i.firstVersion && i.lastVersion && i.firstVersion !== i.lastVersion ? `${i.firstVersion} → ${i.lastVersion}` : i.lastVersion || i.firstVersion || "—"],
    ["Android API", i.apiLevels || "—"],
    ["Son rapor", i.lastAt ? new Date(i.lastAt).toISOString().replace("T", " ").slice(0, 16) + " UTC" : "—"],
  ];
  return [
    "Google Play'in Android vitals verisinde öne çıkan bir hata. Gecelik `play-vitals` işi açtı (functions/src/playVitals.ts); aynı hata için ikinci kayıt açılmaz.",
    "",
    "| | |",
    "|---|---|",
    ...rows.map(([k, v]) => `| ${k} | ${v.replace(/\|/g, "\\|")} |`),
    "",
    i.uri ? `Yığın izi ve örnek raporlar Play Console'da: ${i.uri}` : "Yığın izi ve örnek raporlar Play Console'da: Android vitals > Çökmeler ve ANR'ler.",
  ].join("\n");
}

// ---------------------------------------------------------------- the job

export interface Filed { number: number; url: string; at: number }

export interface VitalsRun { setupNeeded: boolean; filed: number; errors: string[] }

/** Nightly (with the statistics roll-up, so the morning digest has it). */
export async function runPlayVitals(
  db: Db = admin.firestore(),
  now = Date.now(),
  api: Api | null = googleClient([SCOPES.vitals]),
  file: FileIssue | null = githubIssues(),
): Promise<VitalsRun> {
  if (!api) throw new Error("No service account to call Google Play with (GOOGLE_APPLICATION_CREDENTIALS)");
  const [settings, prevSnap] = await Promise.all([db.doc(SETTINGS).get(), db.doc(VITALS).get()]);
  const prev = (prevSnap.data() ?? {}) as Record<string, unknown>;
  const fileIssues = settings.get("fileIssues") !== false;
  const errors: string[] = [];
  const denied: string[] = [];
  const attempt = async <T>(part: string, f: () => Promise<T>): Promise<T | null> => {
    try {
      return await f();
    } catch (e) {
      (setupHint(e) ? denied : errors).push(`${part}: ${describe(e)}`);
      return null;
    }
  };
  const crash = await attempt("çökme oranı", () => rates(api, "crash", now));
  const anr = await attempt("ANR oranı", () => rates(api, "anr", now));
  const found = await attempt("hata listesi", () => issues(api, now));

  // the worst new ones, once each
  const filed: Record<string, Filed> = { ...((prev.filed && typeof prev.filed === "object" ? prev.filed : {}) as Record<string, Filed>) };
  for (const [id, f] of Object.entries(filed)) if (!f || now - (f.at ?? 0) > 365 * 24 * HOUR) delete filed[id];
  const newFiled: Array<{ id: string; number: number; url: string; title: string }> = [];
  if (found && file && fileIssues) {
    for (const i of found.list) {
      if (newFiled.length >= MAX_FILED) break;
      if (filed[i.id] || !worthFiling(i)) continue;
      try {
        const res = await file(issueTitle(i), issueBody(i, found.window));
        filed[i.id] = { number: res.number, url: res.url, at: now };
        newFiled.push({ id: i.id, number: res.number, url: res.url, title: issueTitle(i) });
      } catch (e) {
        errors.push(`GitHub: ${describe(e)}`);
        break;
      }
    }
  }
  const list = (found?.list ?? []).map((i) => (filed[i.id] ? { ...i, filed: filed[i.id].number } : i));
  const allDenied = denied.length > 0 && !crash && !anr && !found;
  await db.doc(VITALS).set({
    lastRunAt: now,
    account: api.account.client_email,
    setup: denied.length > 0 ? { needed: allDenied, error: denied[0], parts: denied, at: now } : null,
    crash: crash ?? prev.crash ?? null,
    anr: anr ?? prev.anr ?? null,
    issues: found ? list : (prev.issues ?? []),
    window: found?.window ?? prev.window ?? "7d",
    filed,
    newFiled,
    errors,
  });
  logger.info(`play-vitals: crash ${crash?.latest ?? "?"}, ANR ${anr?.latest ?? "?"}, ${found?.list.length ?? 0} issue(s), ${newFiled.length} filed`);
  if (errors.length > 0) throw new Error(errors.join(" · "));
  return { setupNeeded: allDenied, filed: newFiled.length, errors };
}
