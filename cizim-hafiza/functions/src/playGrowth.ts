/**
 * Growth figures for the developer panel's "Büyüme" tool, nightly: Google Play's own install reports and Google
 * Analytics' user counts, side by side, so a social video series can be judged by the installs it brought (the
 * store links carry the series as utm_campaign, see the studio's links).
 *
 *  - Google Play writes monthly CSV reports into a Cloud Storage bucket of its own (pubsite_prod_...): installs and
 *    uninstalls a day (stats/installs/installs_<app>_<yyyyMM>_overview.csv) and the store listing's visitors and
 *    acquisitions by traffic source and UTM campaign (stats/store_performance/..._traffic_source.csv). They come a few
 *    days late and are UTF-16. The service account reads them once it is invited in Play Console with "View app
 *    information" (the bucket's name is in Play Console: Download reports > Statistics > Copy Cloud Storage URI).
 *  - Google Analytics (the Firebase project's GA4 property): active and new users a day, and where new users came from.
 *    The service account reads it once it is added to the property as a Viewer.
 *
 * The bucket and the property are set in the panel (growth/config). Either half can be missing; free throughout.
 */
import { logger } from "firebase-functions";
import * as admin from "firebase-admin";
import { Api, GoogleError, SCOPES, describe, googleClient, setupHint } from "./google";
import { PACKAGE } from "./playReviews";

type Db = admin.firestore.Firestore;

export const GROWTH_CONFIG = "growth/config";
export const GROWTH = "growth/summary";
const DAYS = 30;
const DAY = 24 * 3_600_000;

const str = (v: unknown): string => (typeof v === "string" ? v : "");
const int = (s: string | undefined): number => {
  const n = Number(String(s ?? "").replace(/[^0-9.-]/g, ""));
  return Number.isFinite(n) ? Math.round(n) : 0;
};

/** Pure: a report's text: Play's are UTF-16 with a byte-order mark; anything else is read as UTF-8. */
export function decodeCsv(buf: Buffer): string {
  if (buf.length >= 2 && buf[0] === 0xff && buf[1] === 0xfe) return buf.subarray(2).toString("utf16le");
  if (buf.length >= 2 && buf[0] === 0xfe && buf[1] === 0xff) {
    const le = Buffer.from(buf.subarray(2));
    le.swap16();
    return le.toString("utf16le");
  }
  if (buf.length >= 3 && buf[0] === 0xef && buf[1] === 0xbb && buf[2] === 0xbf) return buf.subarray(3).toString("utf8");
  return buf.toString("utf8");
}

/** Pure: CSV rows (quoted fields, doubled quotes, CRLF or LF). */
export function parseCsv(text: string): string[][] {
  const rows: string[][] = [];
  let row: string[] = [];
  let field = "";
  let quoted = false;
  for (let i = 0; i < text.length; i++) {
    const c = text[i];
    if (quoted) {
      if (c === '"' && text[i + 1] === '"') { field += '"'; i++; }
      else if (c === '"') quoted = false;
      else field += c;
    } else if (c === '"') quoted = true;
    else if (c === ",") { row.push(field); field = ""; }
    else if (c === "\n" || c === "\r") {
      if (c === "\r" && text[i + 1] === "\n") i++;
      row.push(field); field = "";
      if (row.some((f) => f !== "")) rows.push(row);
      row = [];
    } else field += c;
  }
  row.push(field);
  if (row.some((f) => f !== "")) rows.push(row);
  return rows;
}

/** The first header among [names] (case and spacing aside) and its column, or -1. */
function column(header: string[], names: string[]): { index: number; name: string } {
  const norm = (s: string) => s.trim().toLowerCase().replace(/\s+/g, " ");
  const h = header.map(norm);
  for (const n of names) {
    const i = h.findIndex((x) => x === norm(n) || x.startsWith(`${norm(n)} (`));
    if (i >= 0) return { index: i, name: header[i].trim() };
  }
  return { index: -1, name: "" };
}

/** Pure: "2026-12-07" from Play's dates (ISO, or "Dec 7, 2026" in older reports). */
export function isoDay(s: string): string {
  const t = s.trim();
  if (/^\d{4}-\d{2}-\d{2}$/.test(t)) return t;
  const ms = Date.parse(`${t} UTC`);
  return Number.isFinite(ms) ? new Date(ms).toISOString().slice(0, 10) : "";
}

export interface InstallDay { d: string; installs: number; uninstalls: number; active: number }

/**
 * Pure: the overview report → one row a day. Play renamed these columns over the years; the newest name is tried first
 * and the name used is kept, so the panel can say what it counts.
 */
export function installsOf(rows: string[][]): { days: InstallDay[]; columns: Record<string, string> } {
  if (rows.length === 0) return { days: [], columns: {} };
  const [header, ...data] = rows;
  const date = column(header, ["Date"]);
  const installs = column(header, ["Daily User Installs", "Install events", "Daily Device Installs"]);
  const uninstalls = column(header, ["Daily User Uninstalls", "Uninstall events", "Daily Device Uninstalls"]);
  const active = column(header, ["Active Device Installs", "Installs on active devices", "Current Device Installs"]);
  const byDay = new Map<string, InstallDay>();
  if (date.index < 0) return { days: [], columns: {} };
  for (const r of data) {
    const d = isoDay(r[date.index] ?? "");
    if (!d) continue;
    const row = byDay.get(d) ?? { d, installs: 0, uninstalls: 0, active: 0 };
    // the country report has a row per country and day; the overview one
    if (installs.index >= 0) row.installs += int(r[installs.index]);
    if (uninstalls.index >= 0) row.uninstalls += int(r[uninstalls.index]);
    if (active.index >= 0) row.active += int(r[active.index]);
    byDay.set(d, row);
  }
  return {
    days: [...byDay.values()].sort((a, b) => (a.d < b.d ? -1 : 1)),
    columns: { installs: installs.name, uninstalls: uninstalls.name, active: active.name },
  };
}

export interface Campaign { campaign: string; source: string; acquisitions: number; visitors: number }
export interface TrafficSource { source: string; acquisitions: number; visitors: number }

/** Pure: the traffic-source report from [since] on → acquisitions by UTM campaign, and by traffic source. */
export function campaignsOf(rows: string[][], since: string): { campaigns: Campaign[]; sources: TrafficSource[] } {
  if (rows.length === 0) return { campaigns: [], sources: [] };
  const [header, ...data] = rows;
  const date = column(header, ["Date"]);
  const source = column(header, ["Traffic source"]);
  const utmSource = column(header, ["UTM source"]);
  const utmCampaign = column(header, ["UTM campaign"]);
  const acq = column(header, ["Store listing acquisitions"]);
  const vis = column(header, ["Store listing visitors"]);
  if (date.index < 0 || acq.index < 0) return { campaigns: [], sources: [] };
  const campaigns = new Map<string, Campaign>();
  const sources = new Map<string, TrafficSource>();
  for (const r of data) {
    const d = isoDay(r[date.index] ?? "");
    if (!d || d < since) continue;
    const a = int(r[acq.index]);
    const v = vis.index >= 0 ? int(r[vis.index]) : 0;
    const s = (source.index >= 0 ? r[source.index] : "").trim() || "Diğer";
    const so = sources.get(s) ?? { source: s, acquisitions: 0, visitors: 0 };
    so.acquisitions += a; so.visitors += v;
    sources.set(s, so);
    const c = (utmCampaign.index >= 0 ? r[utmCampaign.index] : "").trim();
    if (!c) continue;
    const us = (utmSource.index >= 0 ? r[utmSource.index] : "").trim();
    const key = `${c}\u0000${us}`;
    const ca = campaigns.get(key) ?? { campaign: c, source: us, acquisitions: 0, visitors: 0 };
    ca.acquisitions += a; ca.visitors += v;
    campaigns.set(key, ca);
  }
  const top = <T extends { acquisitions: number; visitors: number }>(m: Map<string, T>, n: number) =>
    [...m.values()].sort((a, b) => b.acquisitions - a.acquisitions || b.visitors - a.visitors).slice(0, n);
  return { campaigns: top(campaigns, 20), sources: top(sources, 10) };
}

/** Pure: "202612" for the month of [ms], and [back] months before. */
export function monthOf(ms: number, back = 0): string {
  const d = new Date(ms);
  const t = new Date(Date.UTC(d.getUTCFullYear(), d.getUTCMonth() - back, 1));
  return `${t.getUTCFullYear()}${String(t.getUTCMonth() + 1).padStart(2, "0")}`;
}

/** A bucket object's bytes, or null when it is not there (a month that has not started in the reports yet). */
async function object(api: Api, bucket: string, path: string): Promise<Buffer | null> {
  try {
    return await api.bytes(`https://storage.googleapis.com/storage/v1/b/${encodeURIComponent(bucket)}/o/${encodeURIComponent(path)}?alt=media`);
  } catch (e) {
    if (e instanceof GoogleError && e.status === 404) return null;
    throw e;
  }
}

export async function playReports(api: Api, bucket: string, now: number) {
  const months = [monthOf(now, 1), monthOf(now)];
  const since = new Date(now - DAYS * DAY).toISOString().slice(0, 10);
  const installRows: InstallDay[] = [];
  let columns: Record<string, string> = {};
  const trafficRows: string[][][] = [];
  const files: string[] = [];
  for (const m of months) {
    let buf = await object(api, bucket, `stats/installs/installs_${PACKAGE}_${m}_overview.csv`);
    let name = `installs_${PACKAGE}_${m}_overview.csv`;
    if (!buf) {
      // older buckets have no overview: the country report, summed, says the same
      name = `installs_${PACKAGE}_${m}_country.csv`;
      buf = await object(api, bucket, `stats/installs/${name}`);
    }
    if (buf) {
      const parsed = installsOf(parseCsv(decodeCsv(buf)));
      installRows.push(...parsed.days);
      if (parsed.days.length > 0) columns = parsed.columns;
      files.push(name);
    }
    const traffic = await object(api, bucket, `stats/store_performance/store_performance_${PACKAGE}_${m}_traffic_source.csv`);
    const table = traffic ? parseCsv(decodeCsv(traffic)) : [];
    if (table.length > 0) trafficRows.push(table);
  }
  const days = installRows.filter((d) => d.d >= since).sort((a, b) => (a.d < b.d ? -1 : 1));
  // the two months' traffic reports share a header: one table
  const merged = trafficRows.length > 0 ? [trafficRows[0][0], ...trafficRows.flatMap((t) => t.slice(1))] : [];
  return { days, columns, files, ...campaignsOf(merged, since) };
}

// ---------------------------------------------------------------- Google Analytics

export interface UsersDay { d: string; active: number; newUsers: number; android: number; web: number }
export interface Channel { source: string; medium: string; campaign: string; newUsers: number }

type Report = { rows?: Array<{ dimensionValues?: Array<{ value?: string }>; metricValues?: Array<{ value?: string }> }> };

/** Pure: GA4's daily report (date × platform: activeUsers, newUsers) → one row a day. */
export function usersOf(report: Report): UsersDay[] {
  const byDay = new Map<string, UsersDay>();
  for (const r of report.rows ?? []) {
    const raw = str(r.dimensionValues?.[0]?.value);
    if (!/^\d{8}$/.test(raw)) continue;
    const d = `${raw.slice(0, 4)}-${raw.slice(4, 6)}-${raw.slice(6, 8)}`;
    const platform = str(r.dimensionValues?.[1]?.value).toLowerCase();
    const active = int(r.metricValues?.[0]?.value);
    const row = byDay.get(d) ?? { d, active: 0, newUsers: 0, android: 0, web: 0 };
    row.active += active;
    row.newUsers += int(r.metricValues?.[1]?.value);
    if (platform === "android") row.android += active;
    else if (platform === "web") row.web += active;
    byDay.set(d, row);
  }
  return [...byDay.values()].sort((a, b) => (a.d < b.d ? -1 : 1));
}

export function channelsOf(report: Report): Channel[] {
  return (report.rows ?? []).map((r) => ({
    source: str(r.dimensionValues?.[0]?.value),
    medium: str(r.dimensionValues?.[1]?.value),
    campaign: str(r.dimensionValues?.[2]?.value),
    newUsers: int(r.metricValues?.[0]?.value),
  })).filter((c) => c.newUsers > 0);
}

export async function analytics(api: Api, property: string) {
  const url = `https://analyticsdata.googleapis.com/v1beta/properties/${encodeURIComponent(property)}:runReport`;
  const range = [{ startDate: `${DAYS}daysAgo`, endDate: "yesterday" }];
  const [daily, channels] = await Promise.all([
    api.json<Report>("POST", url, {
      dateRanges: range,
      dimensions: [{ name: "date" }, { name: "platform" }],
      metrics: [{ name: "activeUsers" }, { name: "newUsers" }],
      limit: 500,
    }),
    api.json<Report>("POST", url, {
      dateRanges: range,
      dimensions: [{ name: "firstUserSource" }, { name: "firstUserMedium" }, { name: "firstUserCampaignName" }],
      metrics: [{ name: "newUsers" }],
      orderBys: [{ metric: { metricName: "newUsers" }, desc: true }],
      limit: 15,
    }),
  ]);
  return { days: usersOf(daily), channels: channelsOf(channels) };
}

// ---------------------------------------------------------------- the job

/** "gs://pubsite_prod_rev_0123/stats/installs/" or the bare name → the bucket's name; "" when it is not one of Play's. */
export function bucketOf(input: string): string {
  const m = input.trim().match(/^(?:gs:\/\/)?(pubsite_prod_[A-Za-z0-9_]+)(?:\/.*)?$/);
  return m ? m[1] : "";
}

/** "properties/123456789", "123456789" → "123456789"; "" otherwise. */
export function propertyOf(input: string): string {
  const m = input.trim().match(/^(?:properties\/)?(\d{4,15})$/);
  return m ? m[1] : "";
}

export interface GrowthRun { play: "ok" | "setup" | "off"; ga4: "ok" | "setup" | "off"; errors: string[] }

/** Nightly, after the statistics roll-up. */
export async function runPlayGrowth(db: Db = admin.firestore(), now = Date.now(), api: Api | null = googleClient([SCOPES.storage, SCOPES.analytics])): Promise<GrowthRun> {
  if (!api) throw new Error("No service account to call Google with (GOOGLE_APPLICATION_CREDENTIALS)");
  const [configSnap, prevSnap] = await Promise.all([db.doc(GROWTH_CONFIG).get(), db.doc(GROWTH).get()]);
  const prev = (prevSnap.data() ?? {}) as Record<string, unknown>;
  const bucket = bucketOf(str(configSnap.get("playBucket")));
  const property = propertyOf(str(configSnap.get("ga4Property")));
  const errors: string[] = [];
  const run: GrowthRun = { play: "off", ga4: "off", errors };
  const out: Record<string, unknown> = { lastRunAt: now, account: api.account.client_email, errors };

  if (bucket) {
    try {
      out.play = { ...(await playReports(api, bucket, now)), bucket, setup: null, at: now };
      run.play = "ok";
    } catch (e) {
      const setup = setupHint(e);
      run.play = setup ? "setup" : run.play;
      if (!setup) errors.push(`Play raporları: ${describe(e)}`);
      out.play = { ...((prev.play ?? {}) as Record<string, unknown>), bucket, setup: setup ? { needed: true, error: describe(e) } : null, error: setup ? "" : describe(e) };
    }
  } else out.play = null;

  if (property) {
    try {
      out.ga4 = { ...(await analytics(api, property)), property, setup: null, at: now };
      run.ga4 = "ok";
    } catch (e) {
      const setup = setupHint(e);
      run.ga4 = setup ? "setup" : run.ga4;
      if (!setup) errors.push(`Google Analytics: ${describe(e)}`);
      out.ga4 = { ...((prev.ga4 ?? {}) as Record<string, unknown>), property, setup: setup ? { needed: true, error: describe(e) } : null, error: setup ? "" : describe(e) };
    }
  } else out.ga4 = null;

  await db.doc(GROWTH).set(out);
  logger.info(`play-growth: Play ${run.play}, GA4 ${run.ga4}${errors.length ? `, ${errors.join(" · ")}` : ""}`);
  if (errors.length > 0) throw new Error(errors.join(" · "));
  return run;
}
