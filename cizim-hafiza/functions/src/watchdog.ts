/**
 * Ekonomi bekçisi: a nightly look at the game's economy for cheating, run from functions/src/cli.ts ("economy-watch").
 *
 * The wallet lives on each phone (EconomyLedger.kt), so the server can only judge what the phones publish. What it can
 * see, and what each check uses:
 *  - the cloud backup (users/{uid}/backup/state): balance, the month's earnings by source (goldSources/xpSources) and,
 *    from this version on, its spending by sink (goldOut) and the id of the wallet's lineage on the phone (walletId).
 *    Between two backups of the same wallet, honest gold obeys `balance change = earned - spent`; gold that appears
 *    without being earned is what a memory editor or a patched app leaves behind ("açıklanamayan altın").
 *  - wagers (duels with a stake) and friend gifts (users/{uid}/giftStats): who pays whom. One account always losing to
 *    another, losing with zero right answers, accepting and never playing, or several accounts feeding one, is how gold
 *    is moved between accounts ("altın aktarımı", "toplayıcı hesap").
 *  - referral payouts, the league table, and the per-device ad counters the statistics roll-up keeps (adOutliers).
 *
 * Nothing here punishes anyone: every finding goes to econFindings with its evidence, and the developer decides in the
 * panel ("Ekonomi bekçisi"). Reads are kept small for Firestore's free plan: backups and wagers are read once each
 * (cursors), the per-account baselines and per-pair histories live in 64 + 64 shard documents, and the daily gift
 * counters of closed days are folded into the pair histories and then deleted (the apps only ever read today's).
 */
import * as admin from "firebase-admin";
import { logger } from "firebase-functions";
import { isPlausibleScore, monthStartMsFor } from "./leagueRules";

const HOUR = 3_600_000;
const DAY = 86_400_000;
const ISTANBUL_OFFSET_MS = 3 * HOUR;

// ------------------------------------------------------------------ thresholds (one place, tested)

export const WATCH = {
  SHARDS: 64,
  MAX_BACKUPS_PER_RUN: 4000,
  MAX_WAGERS_PER_RUN: 3000,
  MAX_GIFT_DOCS_PER_RUN: 4000,
  PAGE: 400,
  GIFT_CHUNK: 380,
  /** A wager this old is decided: 24 h to accept, at most 27.5 min to play. */
  WAGER_SETTLE_MS: 26 * HOUR,
  WINDOW_DAYS: 30,
  /** A baseline nobody has refreshed for this long is dropped (the account left). */
  STATE_KEEP_MS: 120 * DAY,
  /** Gold that may differ between a balance and its log for honest reasons (a backup taken mid-payout). */
  GOLD_SLACK: 250,
  GOLD_LOW: 1_000,
  GOLD_MEDIUM: 5_000,
  GOLD_HIGH: 25_000,
  /** The XP runes add up to 30 % to the level XP of every logged amount (RuneEffects.xpPercent). */
  XP_RUNE_FACTOR: 1.3,
  XP_SLACK: 200,
  XP_LOW: 1_000,
  XP_MEDIUM: 3_000,
  XP_HIGH: 15_000,
  /** What an honest player can earn in an hour at most, for the unlogged tail of a month that ended between two backups. */
  HONEST_GOLD_PER_HOUR: 8_000,
  HONEST_XP_PER_HOUR: 2_000,
  PAIR_MIN_DECIDED: 4,
  PAIR_WIN_SHARE: 0.85,
  PAIR_MIN_FLOW: 2_000,
  PAIR_HIGH_FLOW: 10_000,
  PAIR_HIGH_ZERO: 3,
  PAIR_HIGH_FORFEIT: 3,
  GIFT_ONEWAY_FLOW: 15_000,
  ONE_SIDED: 0.8,
  HUB_MIN_SENDERS: 3,
  HUB_MIN_EACH: 2_000,
  HUB_MIN_TOTAL: 10_000,
  HUB_HIGH_SENDERS: 5,
  HUB_HIGH_TOTAL: 30_000,
  REFERRAL_MIN: 5,
  REFERRAL_HIGH: 10,
  REFERRAL_INACTIVE_SHARE: 0.5,
  REFERRAL_INACTIVE_HIGH: 0.7,
  LEAGUE_ROWS: 25,
  LEAGUE_PACE_PER_HOUR: 500,
  LEAGUE_GAP_MIN: 5_000,
  LEAGUE_GAP_SHARE: 0.3,
  ADS_CLICKS_MEDIUM: 3,
  ADS_CLICKS_HIGH: 6,
  ADS_CLICK_RATE: 0.25,
  ADS_REWARDED_MEDIUM: 50,
  ADS_REWARDED_HIGH: 100,
  ADS_REVENUE_SHARE: 0.25,
  ADS_REVENUE_MIN_MICROS: 2_000_000,
  ADS_MIN_DEVICES: 20,
  DEVICE_WINDOW_MS: 14 * DAY,
  DEVICE_SWITCHES: 2,
};

/** EarnSource keys whose XP counts towards the monthly league (EarnSource.countsForLeague). */
export const LEAGUE_SOURCES = new Set(["game", "daily", "online", "ad", "guess", "other"]);

export type Severity = "low" | "medium" | "high";
export const SEVERITY_RANK: Record<Severity, number> = { low: 1, medium: 2, high: 3 };
const SEVERITIES: Severity[] = ["low", "medium", "high"];

export type FindingKind = "wallet" | "xp" | "pair" | "hub" | "gifts" | "referral" | "league" | "ads" | "devices";
/** Kinds whose amount adds up run after run (each run brings a new interval); the others describe a window. */
const CUMULATIVE: ReadonlySet<FindingKind> = new Set<FindingKind>(["wallet", "xp"]);

export interface Finding {
  id: string;
  kind: FindingKind;
  severity: Severity;
  title: string;
  lines: string[];
  uids: string[];
  amount: number;
  metric: Record<string, number>;
  /** For cumulative kinds: the end (sealedAt) of the interval this evidence covers, so a re-run never counts it twice. */
  intervalEnd?: number;
  /** A ceiling for the severity (an estimate is never "high" on its own). */
  maxSeverity?: Severity;
}

const num = (v: unknown, d = 0): number => (typeof v === "number" && Number.isFinite(v) ? v : d);
const str = (v: unknown): string => (typeof v === "string" ? v : "");
const fmt = (n: number): string => Math.round(n).toLocaleString("tr-TR");
const signed = (n: number): string => (n >= 0 ? "+" : "−") + fmt(Math.abs(n));

export function bySeverity(value: number, low: number, medium: number, high: number): Severity | null {
  if (value >= high) return "high";
  if (value >= medium) return "medium";
  if (value >= low) return "low";
  return null;
}

export function capSeverity(s: Severity, cap: Severity | undefined): Severity {
  return cap && SEVERITY_RANK[s] > SEVERITY_RANK[cap] ? cap : s;
}

export function bump(s: Severity): Severity {
  return SEVERITIES[Math.min(SEVERITIES.length - 1, SEVERITY_RANK[s])];
}

/** Positive part of every key's growth from [before] to [after]. */
export function growth(after: Record<string, number>, before: Record<string, number>): Record<string, number> {
  const out: Record<string, number> = {};
  for (const [k, v] of Object.entries(after)) {
    const d = v - (before[k] ?? 0);
    if (d > 0) out[k] = d;
  }
  return out;
}

function numberMap(raw: unknown): Record<string, number> {
  const out: Record<string, number> = {};
  if (raw && typeof raw === "object") {
    for (const [k, v] of Object.entries(raw as Record<string, unknown>)) {
      const n = num(v);
      if (n > 0) out[k] = n;
    }
  }
  return out;
}

const sum = (m: Record<string, number>): number => Object.values(m).reduce((a, b) => a + b, 0);

// ------------------------------------------------------------------ wallets (backup deltas)

/** What the watchdog reads from one cloud backup. */
export interface BackupView {
  uid: string;
  /** "android", "web", or "" from app versions that did not say. */
  client: string;
  walletId: string;
  period: number;
  gold: number;
  goldSources: Record<string, number>;
  outSinks: Record<string, number>;
  hasOut: boolean;
  xp: number;
  xpEarned: number;
  games: number;
  periodXp: number;
  periodId: number;
  sealedAt: number;
  nickname: string;
}

function millisOf(v: unknown): number {
  if (v && typeof v === "object" && typeof (v as { toMillis?: unknown }).toMillis === "function") {
    return (v as { toMillis: () => number }).toMillis();
  }
  return num(v);
}

export function backupView(uid: string, d: Record<string, unknown>): BackupView {
  return {
    uid,
    client: str(d.client),
    walletId: str(d.walletId),
    period: typeof d.earnedPeriod === "number" ? d.earnedPeriod : -1,
    gold: num(d.goldBalance),
    goldSources: numberMap(d.goldSources),
    outSinks: numberMap(d.goldOut),
    hasOut: d.goldOut !== undefined && d.goldOut !== null && typeof d.goldOut === "object",
    xp: num(d.lifetimeXp),
    xpEarned: sum(numberMap(d.xpSources)),
    games: num(d.lifetimeGamesPlayed),
    periodXp: num(d.periodXp),
    periodId: typeof d.periodId === "number" ? d.periodId : -1,
    sealedAt: millisOf(d.sealedAt),
    nickname: str(d.nickname).slice(0, 40),
  };
}

/** The baseline kept per account (compact keys: it is stored by the thousand in shard documents). */
export interface WalletState {
  /** 1 when the fields below come from the phone app (the browser keeps no earning log). */
  a: 0 | 1;
  w: string;
  p: number;
  g: number;
  ge: number;
  go: number;
  ho: 0 | 1;
  x: number;
  xe: number;
  gm: number;
  t: number;
  gs: Record<string, number>;
  os: Record<string, number>;
  /** The latest balance from any client, and when: what the supply numbers add up. */
  b: number;
  bt: number;
  /** Wallet ids seen lately, newest last, with when each was last seen. */
  ws: Array<[string, number]>;
  /** When the account came back to a wallet id it had left (two phones taking turns). */
  sx: number[];
  n: string;
}

export interface WalletCheck {
  comparable: boolean;
  reason: string;
  legacy: boolean;
  crossPeriod: boolean;
  hours: number;
  dGold: number;
  dEarned: number;
  dOut: number;
  unexplainedGold: number;
  dXp: number;
  dXpEarned: number;
  unexplainedXp: number;
  dGames: number;
  minted: Record<string, number>;
  burned: Record<string, number>;
}

function notComparable(reason: string): WalletCheck {
  return {
    comparable: false, reason, legacy: false, crossPeriod: false, hours: 0, dGold: 0, dEarned: 0, dOut: 0, unexplainedGold: 0,
    dXp: 0, dXpEarned: 0, unexplainedXp: 0, dGames: 0, minted: {}, burned: {},
  };
}

/** Start of league month [periodId] in epoch ms (Istanbul midnight on the 1st). */
export function periodStartMs(periodId: number): number {
  return monthStartMsFor(periodId, ISTANBUL_OFFSET_MS);
}

/** The league month (year * 12 + month - 1, Istanbul time) of [ms]. */
export function periodAt(ms: number): number {
  const d = new Date(ms + ISTANBUL_OFFSET_MS);
  return d.getUTCFullYear() * 12 + d.getUTCMonth();
}

/** yyyymmdd of [ms] in Istanbul, as the rules' giftDay() writes it. */
export function istanbulDayKey(ms: number): string {
  const d = new Date(ms + ISTANBUL_OFFSET_MS);
  return `${d.getUTCFullYear()}${String(d.getUTCMonth() + 1).padStart(2, "0")}${String(d.getUTCDate()).padStart(2, "0")}`;
}

/**
 * Compares a new backup with the account's baseline. Only two backups of the same wallet lineage written by the phone
 * app are comparable: the browser keeps no earning log, and a restore, a reinstall, another phone or a new month's log
 * starts a new count. Within a month, `balance change - earned + spent` is zero for an honest wallet (spending only
 * shows from the versions that log it; before that, spent gold hides injected gold but never makes up any). Across one
 * month boundary the old month's last hours are unknown and are allowed for generously.
 */
export function compareWallet(prev: WalletState | undefined, cur: BackupView): WalletCheck {
  if (cur.client === "web") return notComparable("web");
  if (!prev || prev.a !== 1) return notComparable("first");
  if (cur.sealedAt <= prev.t) return notComparable("stale");
  if (cur.period < 0 || prev.p < 0) return notComparable("no-log");
  if (cur.walletId !== prev.w) return notComparable("lineage");
  const legacy = cur.walletId === "";
  const hours = (cur.sealedAt - prev.t) / HOUR;
  const earned = sum(cur.goldSources);
  const out = sum(cur.outSinks);
  const dGold = cur.gold - prev.g;
  const dXp = cur.xp - prev.x;
  const dGames = cur.games - prev.gm;
  if (cur.period === prev.p) {
    if (earned < prev.ge || cur.xpEarned < prev.xe || (cur.hasOut && prev.ho === 1 && out < prev.go)) return notComparable("log-reset");
    const dEarned = earned - prev.ge;
    const dOut = cur.hasOut && prev.ho === 1 ? out - prev.go : 0;
    const dXpEarned = cur.xpEarned - prev.xe;
    return {
      comparable: true, reason: "", legacy, crossPeriod: false, hours, dGold, dEarned, dOut,
      unexplainedGold: dGold - dEarned + dOut,
      dXp, dXpEarned, unexplainedXp: dXp - Math.ceil(dXpEarned * WATCH.XP_RUNE_FACTOR), dGames,
      minted: growth(cur.goldSources, prev.gs),
      burned: cur.hasOut && prev.ho === 1 ? growth(cur.outSinks, prev.os) : {},
    };
  }
  if (cur.period === prev.p + 1) {
    const tailHours = Math.max(0, periodStartMs(cur.period) - prev.t) / HOUR;
    const dOut = cur.hasOut ? out : 0;
    return {
      comparable: true, reason: "", legacy, crossPeriod: true, hours, dGold, dEarned: earned, dOut,
      unexplainedGold: dGold - earned + dOut - WATCH.HONEST_GOLD_PER_HOUR * tailHours,
      dXp, dXpEarned: cur.xpEarned,
      unexplainedXp: dXp - Math.ceil(cur.xpEarned * WATCH.XP_RUNE_FACTOR) - WATCH.HONEST_XP_PER_HOUR * tailHours,
      dGames, minted: { ...cur.goldSources }, burned: cur.hasOut ? { ...cur.outSinks } : {},
    };
  }
  return notComparable("period-gap");
}

/** The baseline after [cur] has been seen. A browser backup moves only the latest balance. */
export function nextWalletState(prev: WalletState | undefined, cur: BackupView): WalletState {
  if (cur.client === "web") {
    const base: WalletState = prev ?? { a: 0, w: "", p: -1, g: 0, ge: 0, go: 0, ho: 0, x: 0, xe: 0, gm: 0, t: 0, gs: {}, os: {}, b: 0, bt: 0, ws: [], sx: [], n: "" };
    return { ...base, b: cur.gold, bt: Math.max(base.bt, cur.sealedAt), n: cur.nickname || base.n };
  }
  const ws = (prev?.ws ?? []).filter(([, at]) => cur.sealedAt - at <= WATCH.DEVICE_WINDOW_MS);
  let sx = (prev?.sx ?? []).filter((at) => cur.sealedAt - at <= WATCH.DEVICE_WINDOW_MS);
  if (cur.walletId) {
    const returning = prev?.a === 1 && prev.w !== cur.walletId && ws.some(([id]) => id === cur.walletId);
    if (returning) sx = [...sx, cur.sealedAt];
    const others = ws.filter(([id]) => id !== cur.walletId);
    ws.length = 0;
    ws.push(...others.slice(-4), [cur.walletId, cur.sealedAt]);
  }
  return {
    a: 1, w: cur.walletId, p: cur.period, g: cur.gold, ge: sum(cur.goldSources), go: sum(cur.outSinks), ho: cur.hasOut ? 1 : 0,
    x: cur.xp, xe: cur.xpEarned, gm: cur.games, t: cur.sealedAt, gs: cur.goldSources, os: cur.outSinks,
    b: cur.gold, bt: cur.sealedAt, ws, sx: sx.slice(-10), n: cur.nickname || prev?.n || "",
  };
}

/** The findings one comparison gives: unexplained gold and unexplained XP. */
export function walletFindings(uid: string, name: string, c: WalletCheck, intervalEnd: number): Finding[] {
  if (!c.comparable) return [];
  const out: Finding[] = [];
  const who = name || uid.slice(0, 8);
  const span = c.hours < 48 ? `${Math.max(1, Math.round(c.hours))} saat` : `${Math.round(c.hours / 24)} gün`;
  const notes: string[] = [];
  if (c.legacy) notes.push("Eski uygulama sürümü: başka bir cihaz ya da geri yükleme yanlış alarm verebilir.");
  if (c.crossPeriod) notes.push("Ay değişimini kapsıyor: önceki ayın son saatlerindeki kazanç cömert bir tahminle düşüldü.");
  const cap: Severity | undefined = c.legacy || c.crossPeriod ? "medium" : undefined;
  const gold = c.unexplainedGold - WATCH.GOLD_SLACK;
  const goldSeverity = bySeverity(gold, WATCH.GOLD_LOW, WATCH.GOLD_MEDIUM, WATCH.GOLD_HIGH);
  if (goldSeverity) {
    out.push({
      id: `wallet_${uid}`, kind: "wallet", severity: capSeverity(goldSeverity, cap), maxSeverity: cap,
      title: `${who}: kazanılmadan gelen altın`,
      lines: [
        `Son kontrolden bu yana (${span}): bakiye ${signed(c.dGold)}, kayıtlı kazanç +${fmt(c.dEarned)}, kayıtlı harcama +${fmt(c.dOut)}.`,
        `Açıklanamayan altın: +${fmt(c.unexplainedGold)}. Oynanan oyun: ${fmt(Math.max(0, c.dGames))}.`,
        ...notes,
      ],
      uids: [uid], amount: Math.round(c.unexplainedGold), intervalEnd,
      metric: { unexplained: Math.round(c.unexplainedGold), dGold: c.dGold, dEarned: c.dEarned, dOut: c.dOut, dGames: c.dGames, hours: Math.round(c.hours) },
    });
  }
  const xp = c.unexplainedXp - WATCH.XP_SLACK;
  const xpSeverity = bySeverity(xp, WATCH.XP_LOW, WATCH.XP_MEDIUM, WATCH.XP_HIGH);
  if (xpSeverity) {
    out.push({
      id: `xp_${uid}`, kind: "xp", severity: capSeverity(xpSeverity, cap), maxSeverity: cap,
      title: `${who}: kazanılmadan gelen XP`,
      lines: [
        `Son kontrolden bu yana (${span}): XP ${signed(c.dXp)}, kayıtlı kazanç +${fmt(c.dXpEarned)} (rünlerle en çok +${fmt(Math.ceil(c.dXpEarned * WATCH.XP_RUNE_FACTOR))}).`,
        `Açıklanamayan XP: +${fmt(c.unexplainedXp)}. Oynanan oyun: ${fmt(Math.max(0, c.dGames))}.`,
        ...notes,
      ],
      uids: [uid], amount: Math.round(c.unexplainedXp), intervalEnd,
      metric: { unexplained: Math.round(c.unexplainedXp), dXp: c.dXp, dEarned: c.dXpEarned, dGames: c.dGames, hours: Math.round(c.hours) },
    });
  }
  return out;
}

/** Two phones taking turns on one account: each holds its own copy of the gold, so the same gold can be spent twice. */
export function deviceFinding(uid: string, s: WalletState, now: number): Finding | null {
  const recent = s.sx.filter((at) => now - at <= WATCH.DEVICE_WINDOW_MS);
  if (recent.length < WATCH.DEVICE_SWITCHES) return null;
  const devices = new Set(s.ws.map(([id]) => id)).size;
  return {
    id: `devices_${uid}`, kind: "devices", severity: "low",
    title: `${s.n || uid.slice(0, 8)}: aynı hesap birden çok cihazda`,
    lines: [
      `Son 14 günde ${recent.length} kez cihazlar arasında gidip geldi (${devices} ayrı cüzdan).`,
      "Her cihaz kendi altın kopyasını tutar: aynı altın iki kez harcanabilir. Tek başına hile değildir; aktarım bulgularıyla birlikte önemlidir.",
    ],
    uids: [uid], amount: recent.length, metric: { switches: recent.length, devices },
  };
}

// ------------------------------------------------------------------ wagers and gifts (pair histories)

/** One day of a pair's history: [settled, decided, aWins, bWins, ties, flowAB, zeroA, zeroB, forfeitA, forfeitB, giftAB, giftBA]. */
export type PairDay = [number, number, number, number, number, number, number, number, number, number, number, number];
export type PairState = Record<string, PairDay>;
const EMPTY_DAY = (): PairDay => [0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0];

export function pairKey(x: string, y: string): { key: string; a: string; b: string } {
  const [a, b] = x < y ? [x, y] : [y, x];
  return { key: `${a}|${b}`, a, b };
}

const dayIndex = (ms: number): number => Math.floor(ms / DAY);

export interface WagerOutcome {
  a: string;
  b: string;
  key: string;
  day: number;
  /** "a" or "b" won, null when nobody did (a tie, declined, expired). */
  winner: "a" | "b" | null;
  decided: boolean;
  stake: number;
  /** The loser answered nothing right in a round of three words or more. */
  zeroLoss: boolean;
  /** The loser accepted and never played (the challenger takes the pot). */
  forfeit: boolean;
}

/** A finished wager as the pair history counts it; null for documents that are not wagers or not decided yet. */
export function wagerOutcome(d: Record<string, unknown>, nowMs: number): WagerOutcome | null {
  const stake = num(d.stake);
  const c = str(d.challengerUid);
  const o = str(d.opponentUid);
  if (![100, 250, 500, 1000].includes(stake) || !c || !o || c === o) return null;
  const stakeAt = millisOf(d.stakeAt);
  if (stakeAt <= 0) return null;
  const words = Array.isArray(d.wordIds) ? d.wordIds.length : 0;
  const { key, a, b } = pairKey(c, o);
  const side = (uid: string): "a" | "b" => (uid === a ? "a" : "b");
  const base = { a, b, key, day: dayIndex(stakeAt), stake };
  const status = str(d.status);
  const finishBy = millisOf(d.acceptedAt) + Math.max(20, words) * 33_000;
  if (status === "FORFEIT" || (status === "ACCEPTED" && millisOf(d.acceptedAt) > 0 && nowMs > finishBy)) {
    return { ...base, winner: side(c), decided: true, zeroLoss: false, forfeit: true };
  }
  if (status === "COMPLETE") {
    const cs = num(d.challengerScore);
    const os = num(d.opponentScore);
    if (cs === os) return { ...base, winner: null, decided: true, zeroLoss: false, forfeit: false };
    const challengerWon = cs > os;
    const loserCorrect = challengerWon ? num(d.opponentCorrectCount) : num(d.challengerCorrectCount);
    return { ...base, winner: side(challengerWon ? c : o), decided: true, zeroLoss: words >= 3 && loserCorrect === 0, forfeit: false };
  }
  if (status === "DECLINED" || status === "EXPIRED" || status === "AWAITING_OPPONENT" || status === "ACCEPTED") {
    return { ...base, winner: null, decided: false, zeroLoss: false, forfeit: false };
  }
  return null;
}

export function addWager(pairs: Map<string, PairState>, w: WagerOutcome): void {
  const state = pairs.get(w.key) ?? {};
  const day = state[String(w.day)] ?? EMPTY_DAY();
  day[0] += 1;
  if (w.decided) {
    day[1] += 1;
    if (w.winner === "a") {
      day[2] += 1;
      day[5] -= w.stake; // b paid a
      if (w.zeroLoss) day[7] += 1;
      if (w.forfeit) day[9] += 1;
    } else if (w.winner === "b") {
      day[3] += 1;
      day[5] += w.stake; // a paid b
      if (w.zeroLoss) day[6] += 1;
      if (w.forfeit) day[8] += 1;
    } else {
      day[4] += 1;
    }
  }
  state[String(w.day)] = day;
  pairs.set(w.key, state);
}

/** A gift counter document of a closed day, users/{from}/giftStats/{yyyymmdd}_{to}: [gold] left [from] for [to]. */
export interface GiftEdge {
  from: string;
  to: string;
  day: number;
  gold: number;
}

/** Reads a giftStats document id: the day it counts and, for a per-friend counter, the friend. */
export function parseGiftStatsId(id: string): { day: string; to: string | null } | null {
  let m = /^(\d{8})$/.exec(id);
  if (m) return { day: m[1], to: null };
  m = /^in_(\d{8})$/.exec(id);
  if (m) return { day: m[1], to: null };
  m = /^(\d{8})_([A-Za-z0-9]{1,128})$/.exec(id);
  if (m) return { day: m[1], to: m[2] };
  return null;
}

export function dayKeyToIndex(dayKey: string): number {
  const y = Number(dayKey.slice(0, 4));
  const mo = Number(dayKey.slice(4, 6));
  const d = Number(dayKey.slice(6, 8));
  return dayIndex(Date.UTC(y, mo - 1, d));
}

export function addGift(pairs: Map<string, PairState>, e: GiftEdge): void {
  if (!e.from || !e.to || e.from === e.to || e.gold <= 0) return;
  const { key, a } = pairKey(e.from, e.to);
  const state = pairs.get(key) ?? {};
  const day = state[String(e.day)] ?? EMPTY_DAY();
  if (e.from === a) day[10] += e.gold;
  else day[11] += e.gold;
  state[String(e.day)] = day;
  pairs.set(key, state);
}

/** Drops days that fell out of the window; false when nothing is left of the pair. */
export function prunePair(state: PairState, today: number): boolean {
  for (const k of Object.keys(state)) if (Number(k) < today - WATCH.WINDOW_DAYS) delete state[k];
  return Object.keys(state).length > 0;
}

export interface PairTotals {
  settled: number;
  decided: number;
  aWins: number;
  bWins: number;
  ties: number;
  flowAB: number;
  zeroA: number;
  zeroB: number;
  forfeitA: number;
  forfeitB: number;
  giftAB: number;
  giftBA: number;
}

export function pairTotals(state: PairState, today: number): PairTotals {
  const t: PairTotals = { settled: 0, decided: 0, aWins: 0, bWins: 0, ties: 0, flowAB: 0, zeroA: 0, zeroB: 0, forfeitA: 0, forfeitB: 0, giftAB: 0, giftBA: 0 };
  for (const [k, d] of Object.entries(state)) {
    if (Number(k) < today - WATCH.WINDOW_DAYS) continue;
    t.settled += d[0]; t.decided += d[1]; t.aWins += d[2]; t.bWins += d[3]; t.ties += d[4]; t.flowAB += d[5];
    t.zeroA += d[6]; t.zeroB += d[7]; t.forfeitA += d[8]; t.forfeitB += d[9]; t.giftAB += d[10]; t.giftBA += d[11];
  }
  return t;
}

type Names = (uid: string) => string;

/** One-way wagers between two accounts (win-trading), and one-way gifts. */
export function pairFindings(a: string, b: string, t: PairTotals, name: Names): Finding[] {
  const out: Finding[] = [];
  const winsTop = Math.max(t.aWins, t.bWins);
  const winner = t.aWins >= t.bWins ? a : b;
  const loser = winner === a ? b : a;
  const flow = Math.abs(t.flowAB);
  const zero = winner === a ? t.zeroB : t.zeroA;
  const forfeits = winner === a ? t.forfeitB : t.forfeitA;
  if (t.decided >= WATCH.PAIR_MIN_DECIDED && winsTop / t.decided >= WATCH.PAIR_WIN_SHARE && flow >= WATCH.PAIR_MIN_FLOW
    && Math.sign(t.flowAB) === (winner === b ? 1 : -1)) {
    const high = flow >= WATCH.PAIR_HIGH_FLOW || zero >= WATCH.PAIR_HIGH_ZERO || forfeits >= WATCH.PAIR_HIGH_FORFEIT;
    const lines = [
      `Son 30 günde ${t.decided} bahisli düellonun ${winsTop} tanesini ${name(winner)} kazandı; ${name(loser)} toplam ${fmt(flow)} altın kaybetti.`,
    ];
    if (zero > 0) lines.push(`${name(loser)} ${zero} düelloda hiç doğru cevap vermeden kaybetti (bilerek kaybetme işareti).`);
    if (forfeits > 0) lines.push(`${name(loser)} ${forfeits} düelloyu kabul edip hiç oynamadı (pot rakibe kaldı).`);
    lines.push("İki hesap aynı kişiye ait olabilir: altın bir hesaptan diğerine taşınıyor olabilir.");
    out.push({
      id: `pair_${pairKey(a, b).key.replace("|", "_")}`, kind: "pair", severity: high ? "high" : "medium",
      title: `${name(loser)} → ${name(winner)}: tek yönlü bahis akışı`,
      lines, uids: [winner, loser], amount: flow,
      metric: { decided: t.decided, wins: winsTop, flow, zeroLosses: zero, forfeits },
    });
  }
  const giftTop = Math.max(t.giftAB, t.giftBA);
  const giftOther = Math.min(t.giftAB, t.giftBA);
  if (giftTop >= WATCH.GIFT_ONEWAY_FLOW && giftOther <= giftTop * (1 - WATCH.ONE_SIDED)) {
    const from = t.giftAB >= t.giftBA ? a : b;
    const to = from === a ? b : a;
    out.push({
      id: `gifts_${pairKey(a, b).key.replace("|", "_")}`, kind: "gifts", severity: "low",
      title: `${name(from)} → ${name(to)}: tek yönlü hediye`,
      lines: [`Son 30 günde ${name(from)}, ${name(to)} için ${fmt(giftTop)} altınlık hediye gönderdi; karşılığı ${fmt(giftOther)}.`],
      uids: [to, from], amount: giftTop, metric: { gifted: giftTop, returned: giftOther },
    });
  }
  return out;
}

/** Net gold each account gave each other one (wagers lost + gifts sent), from the pair histories. */
export interface Flow {
  from: string;
  to: string;
  net: number;
  gross: number;
  back: number;
}

export function flowsOf(a: string, b: string, t: PairTotals): Flow | null {
  // a's losses to b and gifts a→b, against the other way round
  const aToB = Math.max(0, t.flowAB) + t.giftAB;
  const bToA = Math.max(0, -t.flowAB) + t.giftBA;
  if (aToB === bToA) return null;
  return aToB > bToA ? { from: a, to: b, net: aToB - bToA, gross: aToB, back: bToA } : { from: b, to: a, net: bToA - aToB, gross: bToA, back: aToB };
}

/** Accounts several others feed one-sidedly: the shape of farm accounts emptied into a main one. */
export function hubFindings(flows: Flow[], name: Names): Finding[] {
  const byReceiver = new Map<string, Flow[]>();
  for (const f of flows) {
    if (f.net < WATCH.HUB_MIN_EACH || f.back > f.gross * (1 - WATCH.ONE_SIDED)) continue;
    byReceiver.set(f.to, [...(byReceiver.get(f.to) ?? []), f]);
  }
  const out: Finding[] = [];
  for (const [to, list] of byReceiver) {
    const total = list.reduce((s, f) => s + f.net, 0);
    if (list.length < WATCH.HUB_MIN_SENDERS || total < WATCH.HUB_MIN_TOTAL) continue;
    const high = list.length >= WATCH.HUB_HIGH_SENDERS || total >= WATCH.HUB_HIGH_TOTAL;
    const top = [...list].sort((x, y) => y.net - x.net);
    out.push({
      id: `hub_${to}`, kind: "hub", severity: high ? "high" : "medium",
      title: `${name(to)}: ${list.length} hesaptan tek yönlü altın topluyor`,
      lines: [
        `Son 30 günde ${list.length} hesap bahis ve hediyeyle ${name(to)} hesabına net ${fmt(total)} altın aktardı; geri dönen neredeyse yok.`,
        ...top.slice(0, 6).map((f) => `• ${name(f.from)}: ${fmt(f.net)} altın`),
        "Toplayıcı hesap düzeni: çoğu zaman aynı kişinin yan hesapları ana hesabı besler.",
      ],
      uids: [to, ...top.map((f) => f.from)].slice(0, 20), amount: total,
      metric: { senders: list.length, total },
    });
  }
  return out;
}

// ------------------------------------------------------------------ referrals, league, ads

export interface ReferralGrant {
  invitee: string;
  inviter: string;
  grantedAt: number;
}

/**
 * Inviters paid for many invites whose invitees vanished right after the payout: the referral reward farmed with
 * throwaway accounts. [activeAfter] tells, for an invitee, whether it was seen in the week after its payout (null when
 * that week has not passed far enough to say).
 */
export function referralFindings(grants: ReferralGrant[], activeAfter: (g: ReferralGrant) => boolean | null, now: number, name: Names): Finding[] {
  const byInviter = new Map<string, ReferralGrant[]>();
  for (const g of grants) if (now - g.grantedAt <= WATCH.WINDOW_DAYS * DAY) byInviter.set(g.inviter, [...(byInviter.get(g.inviter) ?? []), g]);
  const out: Finding[] = [];
  for (const [inviter, list] of byInviter) {
    if (list.length < WATCH.REFERRAL_MIN) continue;
    const known = list.map(activeAfter).filter((v): v is boolean => v !== null);
    if (known.length < 3) continue;
    const inactive = known.filter((v) => !v).length / known.length;
    if (inactive < WATCH.REFERRAL_INACTIVE_SHARE) continue;
    const high = list.length >= WATCH.REFERRAL_HIGH && inactive >= WATCH.REFERRAL_INACTIVE_HIGH;
    out.push({
      id: `referral_${inviter}`, kind: "referral", severity: high ? "high" : "medium",
      title: `${name(inviter)}: davet ödülü toplama`,
      lines: [
        `Son 30 günde ${list.length} davet ödülü aldı.`,
        `Davet edilenlerin %${Math.round(inactive * 100)} kadarı ödülden sonraki hafta oyuna hiç girmedi (${known.length} hesap bakılabildi).`,
        "Ödül için açılıp bırakılan hesaplar olabilir.",
      ],
      uids: [inviter, ...list.map((g) => g.invitee)].slice(0, 20), amount: list.length,
      metric: { invites: list.length, inactivePercent: Math.round(inactive * 100) },
    });
  }
  return out;
}

export interface LeagueRow {
  uid: string;
  nickname: string;
  periodXp: number;
  totalXp?: number | null;
}

/** A table row whose monthly XP no honest pace reaches, or that the backup's own earning log does not explain. */
export function leagueFindings(
  rows: LeagueRow[], period: number, now: number,
  backups: Map<string, BackupView>, sources: Map<string, Record<string, number>>,
): Finding[] {
  const out: Finding[] = [];
  const start = periodStartMs(period);
  const hours = Math.max(24, (now - start) / HOUR);
  for (const r of rows) {
    const who = r.nickname || r.uid.slice(0, 8);
    const pace = r.periodXp / hours;
    const lines: string[] = [];
    let severity: Severity | null = null;
    if (!isPlausibleScore({ periodXp: r.periodXp, totalXp: r.totalXp ?? null }, start, now)) {
      severity = "high";
      lines.push(`Aylık ${fmt(r.periodXp)} XP, kuralların izin verdiğinden fazla (ya da ömür boyu XP'den büyük). Tabloya ve ödüle zaten alınmıyor.`);
    } else if (pace > WATCH.LEAGUE_PACE_PER_HOUR) {
      severity = "medium";
      lines.push(`Ay başından beri saatte ortalama ${fmt(pace)} XP (gece gündüz): en çalışkan dürüst oyuncular birkaç yüzde kalır.`);
    }
    const b = backups.get(r.uid);
    const src = sources.get(r.uid);
    if (b && src && b.period === period && b.periodId === period && Object.keys(src).length > 0) {
      const countable = Object.entries(src).filter(([k]) => LEAGUE_SOURCES.has(k)).reduce((s, [, v]) => s + v, 0);
      const gap = b.periodXp - countable;
      if (gap >= WATCH.LEAGUE_GAP_MIN && gap >= b.periodXp * WATCH.LEAGUE_GAP_SHARE) {
        severity = severity === "high" ? "high" : "medium";
        lines.push(`Yedekte bu ayın lig XP'si ${fmt(b.periodXp)}, kayıtlı lig kazancı ${fmt(countable)}: ${fmt(gap)} XP açıklanamıyor (uygulama ay içinde güncellendiyse kayıt eksik olabilir).`);
      }
    }
    if (!severity) continue;
    out.push({
      id: `league_${r.uid}_${period}`, kind: "league", severity,
      title: `${who}: lig puanı şüpheli`,
      lines, uids: [r.uid], amount: r.periodXp, metric: { periodXp: r.periodXp, pace: Math.round(pace) },
    });
  }
  return out;
}

/** One device's ad day, as the statistics roll-up keeps it (adminSummary/{day}.adOutliers). */
export interface AdOutlier {
  uid: string;
  shown: number;
  rewarded: number;
  clicks: number;
  revMicros: number;
}

export interface AdDay {
  day: string;
  devices: number;
  revMicros: number;
  rows: AdOutlier[];
}

/** Repeated ad clicks and ad farming: AdMob suspends accounts over invalid traffic, so these are worth a look early. */
export function adFindings(days: AdDay[], name: Names): Finding[] {
  const perUid = new Map<string, { severity: Severity; lines: string[]; clicks: number; rewarded: number }>();
  for (const day of days) {
    for (const r of day.rows) {
      const lines: string[] = [];
      let severity: Severity | null = null;
      const rate = r.clicks / Math.max(1, r.shown);
      if (r.clicks >= WATCH.ADS_CLICKS_HIGH || (r.clicks >= WATCH.ADS_CLICKS_MEDIUM && rate >= WATCH.ADS_CLICK_RATE)) {
        severity = r.clicks >= WATCH.ADS_CLICKS_HIGH ? "high" : "medium";
        lines.push(`${day.day}: ${r.clicks} reklam tıklaması / ${r.shown} gösterim (%${Math.round(rate * 100)}).`);
      }
      const rewardedSeverity = bySeverity(r.rewarded, Number.MAX_SAFE_INTEGER, WATCH.ADS_REWARDED_MEDIUM, WATCH.ADS_REWARDED_HIGH);
      if (rewardedSeverity) {
        severity = severity && SEVERITY_RANK[severity] >= SEVERITY_RANK[rewardedSeverity] ? severity : rewardedSeverity;
        lines.push(`${day.day}: ${r.rewarded} ödüllü reklam izlendi.`);
      }
      if (day.devices >= WATCH.ADS_MIN_DEVICES && day.revMicros >= WATCH.ADS_REVENUE_MIN_MICROS && r.revMicros >= day.revMicros * WATCH.ADS_REVENUE_SHARE) {
        severity = severity ?? "medium";
        lines.push(`${day.day}: günün reklam gelirinin %${Math.round((r.revMicros / day.revMicros) * 100)} kadarı bu cihazdan.`);
      }
      if (!severity) continue;
      const seen = perUid.get(r.uid);
      if (seen) {
        seen.lines.push(...lines);
        seen.clicks += r.clicks;
        seen.rewarded += r.rewarded;
        if (SEVERITY_RANK[severity] > SEVERITY_RANK[seen.severity]) seen.severity = severity;
      } else {
        perUid.set(r.uid, { severity, lines, clicks: r.clicks, rewarded: r.rewarded });
      }
    }
  }
  return [...perUid.entries()].map(([uid, v]) => ({
    id: `ads_${uid}`, kind: "ads" as const, severity: v.severity,
    title: `${name(uid)}: reklam kullanımı olağandışı`,
    lines: [...v.lines, "AdMob geçersiz trafik yüzünden hesabı askıya alabilir: tekrar ederse bu hesaba reklamı kapat."],
    uids: [uid], amount: v.clicks, metric: { clicks: v.clicks, rewarded: v.rewarded },
  }));
}

/** Per-device ad numbers from a statistics row's counters (AdminStats keys `ad__<placement>__<event>`, `rev__<placement>__micros`). */
export function adNumbers(counts: Record<string, unknown>): Omit<AdOutlier, "uid"> {
  let shown = 0;
  let rewarded = 0;
  let clicks = 0;
  let revMicros = 0;
  for (const [k, v] of Object.entries(counts)) {
    const n = num(v);
    if (n <= 0) continue;
    if (k.startsWith("ad__")) {
      if (k.endsWith("__interstitial_shown") || k.endsWith("__reward_earned") || k.endsWith("__reward_skipped")) shown += n;
      if (k.endsWith("__reward_earned")) rewarded += n;
      if (k.endsWith("__clicked")) clicks += n;
    } else if (k.startsWith("rev__") && k.endsWith("__micros")) {
      revMicros += n;
    }
  }
  return { shown, rewarded, clicks, revMicros };
}

/** Whether a device's ad day is worth keeping for the watchdog (the roll-up keeps the most notable few). */
export function isAdOutlier(n: Omit<AdOutlier, "uid">): boolean {
  return n.clicks >= 2 || n.rewarded >= 40 || n.revMicros >= 1_000_000;
}

// ------------------------------------------------------------------ findings: repeat offenders and merging

/** A finding about someone who was punished before weighs more. */
export function withHistory(f: Finding, strikes: number): Finding {
  if (strikes <= 0) return f;
  const severity = strikes >= 2 ? capSeverity(bump(f.severity), f.maxSeverity) : f.severity;
  return { ...f, severity, lines: [...f.lines, `Daha önce ${strikes} ceza almış.`], metric: { ...f.metric, strikes } };
}

export type FindingStatus = "open" | "resolved" | "dismissed";

export interface StoredFinding {
  kind: FindingKind;
  severity: Severity;
  title: string;
  lines: string[];
  uids: string[];
  amount: number;
  total: number;
  metric: Record<string, number>;
  status: FindingStatus;
  firstSeenAt: number;
  lastSeenAt: number;
  seenCount: number;
  lastIntervalEnd: number;
  /** The amount when the developer closed it (resolved or dismissed); what a reopening is measured against. */
  closedAmount?: number;
  reopenedAt?: number;
  note?: string;
  action?: string;
  resolvedAt?: number;
  resolvedBy?: string;
}

/** Severity for a running total of a cumulative kind. */
function totalSeverity(kind: FindingKind, total: number): Severity | null {
  if (kind === "wallet") return bySeverity(total, WATCH.GOLD_LOW, WATCH.GOLD_MEDIUM, WATCH.GOLD_HIGH);
  if (kind === "xp") return bySeverity(total, WATCH.XP_LOW, WATCH.XP_MEDIUM, WATCH.XP_HIGH);
  return null;
}

/**
 * Folds a fresh finding into what is stored under its id. Null when nothing changes (an interval already counted).
 * [alert] is true when the developer should hear about it now: a new finding, a reopened one, or one that turned high.
 *  - Wallet and XP findings add up interval after interval; a closed one opens again with new evidence.
 *  - The others describe the last 30 days; a closed one opens again only when it has grown (by half for a false
 *    alarm, by a quarter for a resolved one).
 */
export function mergeFinding(existing: StoredFinding | undefined, fresh: Finding, now: number): { doc: StoredFinding; alert: boolean } | null {
  const cumulative = CUMULATIVE.has(fresh.kind);
  if (!existing) {
    return {
      doc: {
        kind: fresh.kind, severity: fresh.severity, title: fresh.title, lines: fresh.lines, uids: fresh.uids, amount: fresh.amount,
        total: fresh.amount, metric: fresh.metric, status: "open", firstSeenAt: now, lastSeenAt: now, seenCount: 1,
        lastIntervalEnd: fresh.intervalEnd ?? 0,
      },
      alert: true,
    };
  }
  if (cumulative && fresh.intervalEnd !== undefined && existing.lastIntervalEnd >= fresh.intervalEnd) return null;
  // A closed wallet finding that opens again counts from here: what was there when it was closed has been dealt with
  // (taken back, or judged a false alarm) and is only mentioned.
  const restart = cumulative && existing.status !== "open";
  const total = cumulative && !restart ? existing.total + fresh.amount : fresh.amount;
  let severity = fresh.severity;
  if (cumulative) {
    const byTotal = totalSeverity(fresh.kind, total);
    if (byTotal && SEVERITY_RANK[byTotal] > SEVERITY_RANK[severity]) severity = capSeverity(byTotal, fresh.maxSeverity);
  }
  let status = existing.status;
  let reopenedAt = existing.reopenedAt;
  const lines = [...fresh.lines];
  const closedAs = existing.status === "dismissed" ? "yanlış alarm" : "çözüldü";
  if (restart) {
    lines.push(`Daha önce ${closedAs} olarak kapatılmıştı (${fmt(existing.closedAmount ?? existing.total)}); yeni kanıtla yeniden açıldı.`);
    status = "open";
    reopenedAt = now;
  } else if (!cumulative && status !== "open") {
    const factor = status === "dismissed" ? 1.5 : 1.25;
    if (total >= Math.max(1, existing.closedAmount ?? existing.total) * factor) {
      lines.push(`Daha önce ${closedAs} olarak kapatılmıştı (${fmt(existing.closedAmount ?? existing.total)}); büyüdüğü için yeniden açıldı.`);
      status = "open";
      reopenedAt = now;
    }
  }
  const reopened = existing.status !== "open" && status === "open";
  const turnedHigh = status === "open" && severity === "high" && existing.severity !== "high";
  const doc: StoredFinding = {
    ...existing,
    severity, title: fresh.title, lines, uids: fresh.uids, amount: fresh.amount, total, metric: fresh.metric, status,
    lastSeenAt: now, seenCount: existing.seenCount + 1,
    lastIntervalEnd: Math.max(existing.lastIntervalEnd, fresh.intervalEnd ?? 0),
  };
  if (reopenedAt !== undefined) doc.reopenedAt = reopenedAt;
  return { doc, alert: reopened || turnedHigh };
}

// ------------------------------------------------------------------ shards

/** Which of [shards] documents holds [key] (FNV-1a, stable across runs and machines). */
export function shardOf(key: string, shards: number = WATCH.SHARDS): number {
  let h = 0x811c9dc5;
  for (let i = 0; i < key.length; i++) {
    h ^= key.charCodeAt(i);
    h = Math.imul(h, 0x01000193) >>> 0;
  }
  return h % shards;
}

const shardId = (prefix: string, i: number): string => `${prefix}${String(i).padStart(2, "0")}`;

/** A shard's JSON stays well under Firestore's 1 MiB document limit: the entries seen longest ago go first. */
export function trimShard<T>(entries: Map<string, T>, seenAt: (v: T) => number, maxBytes = 900_000): Map<string, T> {
  let json = JSON.stringify(Object.fromEntries(entries));
  if (json.length <= maxBytes) return entries;
  const sorted = [...entries.entries()].sort((x, y) => seenAt(y[1]) - seenAt(x[1]));
  while (sorted.length > 0 && json.length > maxBytes) {
    sorted.splice(Math.floor(sorted.length * 0.9));
    json = JSON.stringify(Object.fromEntries(sorted));
  }
  return new Map(sorted);
}

// ------------------------------------------------------------------ the nightly run

type Db = admin.firestore.Firestore;
type Doc = admin.firestore.DocumentSnapshot;
type QueryDoc = admin.firestore.QueryDocumentSnapshot;

export interface WatchReport {
  backups: number;
  wagers: number;
  giftDocs: number;
  giftDeleted: number;
  referrals: number;
  leagueRows: number;
  adRows: number;
  findings: number;
  written: number;
  alerts: Array<{ id: string; severity: Severity; title: string }>;
}

async function loadShards<T>(db: Db, collection: string, prefix: string): Promise<Array<Map<string, T>>> {
  const refs = Array.from({ length: WATCH.SHARDS }, (_, i) => db.doc(`${collection}/${shardId(prefix, i)}`));
  const snaps = await db.getAll(...refs);
  return snaps.map((s) => {
    const raw = s.exists ? (s.get("data") as string | undefined) : undefined;
    if (!raw) return new Map<string, T>();
    try {
      return new Map<string, T>(Object.entries(JSON.parse(raw) as Record<string, T>));
    } catch {
      return new Map<string, T>();
    }
  });
}

function shardWrite(db: Db, batch: admin.firestore.WriteBatch, collection: string, prefix: string, i: number, data: Map<string, unknown>, now: number): void {
  batch.set(db.doc(`${collection}/${shardId(prefix, i)}`), { data: JSON.stringify(Object.fromEntries(data)), entries: data.size, updatedAt: now });
}

function tsFrom(raw: unknown, fallbackMs: number): admin.firestore.Timestamp {
  if (raw && typeof raw === "object" && "s" in (raw as Record<string, unknown>)) {
    const r = raw as { s: unknown; n: unknown };
    return new admin.firestore.Timestamp(num(r.s), num(r.n));
  }
  return admin.firestore.Timestamp.fromMillis(fallbackMs);
}

const tsTo = (t: admin.firestore.Timestamp): { s: number; n: number } => ({ s: t.seconds, n: t.nanoseconds });

export async function runEconomyWatch(db: Db = admin.firestore(), now = Date.now()): Promise<WatchReport | null> {
  const stateRef = db.doc("econWatch/state");
  const state = await db.runTransaction(async (tx) => {
    const s = await tx.get(stateRef);
    if (num(s.get("runningUntil")) > now) return null;
    tx.set(stateRef, { runningUntil: now + 25 * 60_000 }, { merge: true });
    return (s.data() ?? {}) as Record<string, unknown>;
  });
  if (!state) {
    logger.warn("economy-watch: another run is still going, skipped");
    return null;
  }
  try {
    return await watch(db, now, state);
  } finally {
    await stateRef.set({ runningUntil: 0 }, { merge: true });
  }
}

async function watch(db: Db, now: number, state: Record<string, unknown>): Promise<WatchReport> {
  const report: WatchReport = { backups: 0, wagers: 0, giftDocs: 0, giftDeleted: 0, referrals: 0, leagueRows: 0, adRows: 0, findings: 0, written: 0, alerts: [] };
  // names seen along the way, for the findings' titles
  const names = new Map<string, string>();
  const remember = (uid: string, name: string) => {
    if (uid && name && !names.has(uid)) names.set(uid, name.slice(0, 40));
  };
  const config = await db.doc("econWatch/config").get();
  const allow = new Set<string>(((config.get("allow") as unknown[] | undefined) ?? []).filter((x): x is string => typeof x === "string"));
  const today = dayIndex(now);
  const fresh: Finding[] = [];
  // Findings whose titles name accounts this run may know only by id: built once the names are looked up.
  const later: Array<(n: Names) => Finding[]> = [];

  // ---- wallets
  const wallets = await loadShards<WalletState>(db, "econWatchState", "w");
  const nameOf = (uid: string): string => names.get(uid) || wallets[shardOf(uid)].get(uid)?.n || uid.slice(0, 8);
  const walletDirty = new Set<number>();
  const backupCursor = tsFrom(state.backupCursor, 0);
  let lastBackup = backupCursor;
  const minted: Record<string, number> = {};
  const burned: Record<string, number> = {};
  const leagueBackups = new Map<string, BackupView>();
  let after: QueryDoc | null = null;
  while (report.backups < WATCH.MAX_BACKUPS_PER_RUN) {
    let q = db.collectionGroup("backup").where("sealedAt", ">", backupCursor).orderBy("sealedAt").limit(WATCH.PAGE);
    if (after) q = q.startAfter(after);
    const page = await q.get();
    if (page.empty) break;
    for (const doc of page.docs) {
      after = doc;
      report.backups++;
      const sealed = doc.get("sealedAt");
      if (sealed instanceof admin.firestore.Timestamp) lastBackup = sealed;
      const uid = doc.ref.parent.parent?.id;
      if (doc.id !== "state" || !uid || doc.ref.parent.parent?.parent.id !== "users") continue;
      const view = backupView(uid, doc.data());
      remember(uid, view.nickname);
      const i = shardOf(uid);
      const prev = wallets[i].get(uid);
      const check = compareWallet(prev, view);
      if (check.comparable) {
        for (const [k, v] of Object.entries(check.minted)) minted[k] = (minted[k] ?? 0) + v;
        for (const [k, v] of Object.entries(check.burned)) burned[k] = (burned[k] ?? 0) + v;
        if (!allow.has(uid)) fresh.push(...walletFindings(uid, view.nickname, check, view.sealedAt));
      }
      const next = nextWalletState(prev, view);
      wallets[i].set(uid, next);
      walletDirty.add(i);
      if (!allow.has(uid)) {
        const dev = deviceFinding(uid, next, now);
        if (dev && view.client !== "web" && next.sx[next.sx.length - 1] === view.sealedAt) fresh.push(dev);
      }
    }
    if (page.size < WATCH.PAGE) break;
  }

  // ---- wagers (each read once, when decided)
  const pairs = await loadShards<PairState>(db, "econWatchPairs", "p");
  const pairMap = new Map<string, PairState>();
  pairs.forEach((m) => m.forEach((v, k) => pairMap.set(k, v)));
  const touchedPairs = new Set<string>();
  const wagerCursor = tsFrom(state.wagerCursor, now - WATCH.WINDOW_DAYS * DAY);
  const settledBefore = admin.firestore.Timestamp.fromMillis(now - WATCH.WAGER_SETTLE_MS);
  let lastWager = wagerCursor;
  let wagerAfter: QueryDoc | null = null;
  let staked = 0;
  while (report.wagers < WATCH.MAX_WAGERS_PER_RUN) {
    let q = db.collection("duels").where("stakeAt", ">", wagerCursor).where("stakeAt", "<=", settledBefore).orderBy("stakeAt")
      .select("challengerUid", "opponentUid", "challengerName", "opponentName", "stake", "stakeAt", "status", "challengerScore", "opponentScore",
        "challengerCorrectCount", "opponentCorrectCount", "wordIds", "acceptedAt")
      .limit(WATCH.PAGE);
    if (wagerAfter) q = q.startAfter(wagerAfter);
    const page = await q.get();
    if (page.empty) break;
    for (const doc of page.docs) {
      wagerAfter = doc;
      report.wagers++;
      const at = doc.get("stakeAt");
      if (at instanceof admin.firestore.Timestamp) lastWager = at;
      const w = wagerOutcome(doc.data(), now);
      if (!w) continue;
      addWager(pairMap, w);
      touchedPairs.add(w.key);
      if (w.decided && w.winner) staked += w.stake;
      remember(str(doc.get("challengerUid")), str(doc.get("challengerName")));
      remember(str(doc.get("opponentUid")), str(doc.get("opponentName")));
    }
    if (page.size < WATCH.PAGE) break;
  }

  // ---- gift counters of closed days: folded into the pair histories, then deleted (each batch atomic)
  const todayKey = istanbulDayKey(now);
  let giftGold = 0;
  let giftAfter: QueryDoc | null = null;
  let pending: QueryDoc[] = [];
  const commitPairs = async (deletes: QueryDoc[]) => {
    const batch = db.batch();
    const dirty = new Set<number>([...touchedPairs].map((k) => shardOf(k)));
    for (const i of dirty) {
      const m = new Map<string, unknown>();
      for (const [k, v] of pairMap) if (shardOf(k) === i && prunePair(v, today)) m.set(k, v);
      shardWrite(db, batch, "econWatchPairs", "p", i, m, now);
    }
    batch.set(db.doc("econWatch/state"), { wagerCursor: tsTo(lastWager) }, { merge: true });
    deletes.forEach((d) => batch.delete(d.ref));
    await batch.commit();
    report.giftDeleted += deletes.length;
    report.written += dirty.size + 1 + deletes.length;
  };
  while (report.giftDocs < WATCH.MAX_GIFT_DOCS_PER_RUN) {
    let q = db.collectionGroup("giftStats").limit(WATCH.PAGE);
    if (giftAfter) q = q.startAfter(giftAfter);
    const page = await q.get();
    if (page.empty) break;
    for (const doc of page.docs) {
      giftAfter = doc;
      report.giftDocs++;
      const parsed = parseGiftStatsId(doc.id);
      const from = doc.ref.parent.parent?.id;
      if (!parsed || !from || parsed.day >= todayKey) continue;
      if (parsed.to) {
        const gold = num(doc.get("gold"));
        addGift(pairMap, { from, to: parsed.to, day: dayKeyToIndex(parsed.day), gold });
        touchedPairs.add(pairKey(from, parsed.to).key);
        giftGold += gold;
      }
      pending.push(doc);
      if (pending.length >= WATCH.GIFT_CHUNK) {
        await commitPairs(pending);
        pending = [];
      }
    }
    if (page.size < WATCH.PAGE) break;
  }
  await commitPairs(pending);

  // ---- pair, gift and hub findings over the window
  const flows: Flow[] = [];
  for (const [key, st] of pairMap) {
    const [a, b] = key.split("|");
    const t = pairTotals(st, today);
    if (t.settled === 0 && t.giftAB === 0 && t.giftBA === 0) continue;
    if (!(allow.has(a) && allow.has(b))) later.push((n) => pairFindings(a, b, t, n));
    const f = flowsOf(a, b, t);
    if (f) flows.push(f);
  }
  later.push((n) => hubFindings(flows, n).filter((f) => !allow.has(f.uids[0])));

  // ---- referrals (30 days, a handful of documents)
  const referralSnap = await db.collection("referrals").where("grantedAt", ">=", now - WATCH.WINDOW_DAYS * DAY).get();
  const grants: ReferralGrant[] = referralSnap.docs.map((d) => ({ invitee: d.id, inviter: str(d.get("inviterUid")), grantedAt: num(d.get("grantedAt")) }))
    .filter((g) => g.inviter && g.grantedAt > 0);
  report.referrals = grants.length;
  if (grants.length > 0) {
    const days = Array.from({ length: 9 }, (_, i) => new Date(now - (i + 1) * DAY).toISOString().slice(0, 10));
    const seen = new Map<string, Set<string>>();
    const uidDocs = await db.getAll(...days.map((d) => db.doc(`adminSummaryUids/${d}`)));
    uidDocs.forEach((s, i) => seen.set(days[i], new Set<string>(((s.get("uids") as string[] | undefined) ?? []))));
    const activeAfter = (g: ReferralGrant): boolean | null => {
      let looked = 0;
      for (let k = 1; k <= 7; k++) {
        const day = new Date(g.grantedAt + k * DAY).toISOString().slice(0, 10);
        const set = seen.get(day);
        if (!set) continue;
        looked++;
        if (set.has(g.invitee)) return true;
      }
      return looked >= 3 ? false : null;
    };
    later.push((n) => referralFindings(grants, activeAfter, now, n).filter((f) => !allow.has(f.uids[0])));
  }

  // ---- league table
  const period = periodAt(now);
  const leagueSnap = await db.collection("users").where("periodId", "==", period).orderBy("periodXp", "desc").limit(WATCH.LEAGUE_ROWS)
    .select("nickname", "periodXp", "totalXp").get();
  const rows: LeagueRow[] = leagueSnap.docs.map((d) => ({
    uid: d.id, nickname: str(d.get("nickname")), periodXp: num(d.get("periodXp")), totalXp: typeof d.get("totalXp") === "number" ? (d.get("totalXp") as number) : null,
  }));
  report.leagueRows = rows.length;
  rows.forEach((r) => remember(r.uid, r.nickname));
  const hoursIn = Math.max(24, (now - periodStartMs(period)) / HOUR);
  const toCheck = rows.filter((r, i) => i < 5 || r.periodXp / hoursIn > WATCH.LEAGUE_PACE_PER_HOUR / 2).slice(0, 10);
  const xpSources = new Map<string, Record<string, number>>();
  if (toCheck.length > 0) {
    const snaps = await db.getAll(...toCheck.map((r) => db.doc(`users/${r.uid}/backup/state`)));
    snaps.forEach((s, i) => {
      if (!s.exists) return;
      const data = s.data() ?? {};
      leagueBackups.set(toCheck[i].uid, backupView(toCheck[i].uid, data));
      xpSources.set(toCheck[i].uid, numberMap(data.xpSources));
    });
  }
  fresh.push(...leagueFindings(rows, period, now, leagueBackups, xpSources).filter((f) => !allow.has(f.uids[0])));

  // ---- ads (the roll-up keeps each day's notable devices)
  const adDays: AdDay[] = [];
  const adRefs = [1, 2].map((i) => new Date(now - i * DAY).toISOString().slice(0, 10));
  const adSnaps = await db.getAll(...adRefs.map((d) => db.doc(`adminSummary/${d}`)));
  adSnaps.forEach((s, i) => {
    const raw = (s.get("adOutliers") as unknown[] | undefined) ?? [];
    const rowsOf = raw.map((r) => r as Record<string, unknown>).map((r) => ({
      uid: str(r.uid), shown: num(r.shown), rewarded: num(r.rewarded), clicks: num(r.clicks), revMicros: num(r.revMicros),
    })).filter((r) => r.uid);
    report.adRows += rowsOf.length;
    adDays.push({ day: adRefs[i], devices: num(s.get("devices")), revMicros: num(s.get("adRevMicros")), rows: rowsOf });
  });
  later.push((n) => adFindings(adDays, n).filter((f) => !allow.has(f.uids[0])));

  // ---- names for the accounts those findings are about, then the findings themselves
  const draft = later.flatMap((build) => build(nameOf));
  const unnamed = [...new Set(draft.flatMap((f) => f.uids.slice(0, 8)))].filter((u) => !names.has(u) && !wallets[shardOf(u)].get(u)?.n).slice(0, 300);
  for (let i = 0; i < unnamed.length; i += 100) {
    const snaps = await db.getAll(...unnamed.slice(i, i + 100).map((u) => db.doc(`users/${u}`)), { fieldMask: ["nickname"] });
    snaps.forEach((s) => remember(s.id, str(s.get("nickname"))));
  }
  fresh.push(...(unnamed.length > 0 ? later.flatMap((build) => build(nameOf)) : draft));

  // ---- repeat offenders, then merge with what is stored
  const subjects = [...new Set(fresh.map((f) => f.uids[0]))];
  const strikes = new Map<string, number>();
  for (let i = 0; i < subjects.length; i += 100) {
    const snaps = await db.getAll(...subjects.slice(i, i + 100).map((u) => db.doc(`moderationStrikes/${u}`)));
    snaps.forEach((s) => strikes.set(s.id, num(s.get("count"))));
  }
  const byId = new Map<string, Finding>();
  for (const f of fresh) {
    const weighed = withHistory(f, strikes.get(f.uids[0]) ?? 0);
    const seen = byId.get(f.id);
    // a wallet seen twice in one run (two pages of backups never repeat an account, but be safe): keep the bigger one
    if (!seen || weighed.amount > seen.amount) byId.set(f.id, weighed);
  }
  report.findings = byId.size;
  const ids = [...byId.keys()];
  const existing = new Map<string, StoredFinding>();
  for (let i = 0; i < ids.length; i += 100) {
    const snaps: Doc[] = await db.getAll(...ids.slice(i, i + 100).map((id) => db.doc(`econFindings/${id}`)));
    snaps.forEach((s) => { if (s.exists) existing.set(s.id, s.data() as StoredFinding); });
  }
  let batch = db.batch();
  let inBatch = 0;
  for (const [id, f] of byId) {
    const merged = mergeFinding(existing.get(id), f, now);
    if (!merged) continue;
    const names2 = merged.doc.uids.map((u) => names.get(u) || wallets[shardOf(u)].get(u)?.n || "");
    batch.set(db.doc(`econFindings/${id}`), { ...merged.doc, names: names2, updatedAt: now });
    report.written++;
    if (merged.alert && merged.doc.status === "open") report.alerts.push({ id, severity: merged.doc.severity, title: merged.doc.title });
    if (++inBatch >= 400) {
      await batch.commit();
      batch = db.batch();
      inBatch = 0;
    }
  }
  if (inBatch > 0) await batch.commit();

  // ---- baselines and the backup cursor, together
  const walletBatch = db.batch();
  for (const i of walletDirty) {
    const kept = new Map<string, WalletState>();
    for (const [uid, s] of wallets[i]) if (now - Math.max(s.t, s.bt) <= WATCH.STATE_KEEP_MS) kept.set(uid, s);
    wallets[i] = trimShard(kept, (s) => Math.max(s.t, s.bt));
    shardWrite(db, walletBatch, "econWatchState", "w", i, wallets[i] as Map<string, unknown>, now);
  }
  walletBatch.set(db.doc("econWatch/state"), { backupCursor: tsTo(lastBackup), lastRunAt: now }, { merge: true });
  await walletBatch.commit();
  report.written += walletDirty.size + 1;

  // ---- summary for the panel: the run, what is open, and the shape of the economy
  const balances: Array<{ uid: string; gold: number; name: string }> = [];
  for (const m of wallets) for (const [uid, s] of m) if (now - s.bt <= 60 * DAY) balances.push({ uid, gold: s.b, name: s.n });
  balances.sort((x, y) => y.gold - x.gold);
  const supply = balances.reduce((s, b) => s + b.gold, 0);
  const median = balances.length ? balances[Math.floor(balances.length / 2)].gold : 0;
  const openSnap = await db.collection("econFindings").where("status", "==", "open").select("severity").get();
  const open = { high: 0, medium: 0, low: 0 };
  openSnap.docs.forEach((d) => { const s = str(d.get("severity")) as Severity; if (s in open) open[s]++; });
  const summaryRef = db.doc("econWatch/summary");
  const previous = await summaryRef.get();
  const dayKey = new Date(now).toISOString().slice(0, 10);
  const series = (((previous.get("series") as Array<Record<string, unknown>> | undefined) ?? []).filter((r) => r.day !== dayKey)).slice(-59);
  series.push({ day: dayKey, supply, accounts: balances.length, minted: sum(minted), burned: sum(burned), staked, gifted: giftGold });
  await summaryRef.set({
    lastRunAt: now,
    scanned: { backups: report.backups, wagers: report.wagers, giftDocs: report.giftDocs, referrals: report.referrals, leagueRows: report.leagueRows, adRows: report.adRows },
    open,
    newAlerts: report.alerts.length,
    // what this run found, most severe first: the hourly admin-watch pushes it to the developer's phone in the morning
    alerts: [...report.alerts].sort((x, y) => SEVERITY_RANK[y.severity] - SEVERITY_RANK[x.severity]).slice(0, 5),
    supply: { gold: supply, accounts: balances.length, median, top: balances.slice(0, 10).map((b) => ({ uid: b.uid, gold: b.gold, name: b.name })) },
    minted, burned, staked, gifted: giftGold,
    series,
  });
  report.written++;
  logger.info(`economy-watch: ${report.backups} backups, ${report.wagers} wagers, ${report.giftDocs} gift counters (${report.giftDeleted} folded), ` +
    `${report.findings} findings, ${report.alerts.length} to alert, open ${open.high}/${open.medium}/${open.low}`);
  return report;
}
