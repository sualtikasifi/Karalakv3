import test from "node:test";
import assert from "node:assert/strict";
import { createVerify, generateKeyPairSync } from "node:crypto";
import {
  GoogleClient, GoogleError, errorOf, jwtAssertion, setupHint, query, SCOPES,
} from "../lib/google.js";
import {
  parseReview, guessLanguage, languageOf, flagsOf, kindOf, decide, TEMPLATES, LANGS, MAX_REPLY, fingerprint, weekOf,
  runPlayReviews, REVIEWS, SUMMARY, SETTINGS,
} from "../lib/playReviews.js";
import {
  latestDaily, timeline, parseRows, latestRate, parseIssue, intervalParams, worthFiling, issueTitle, issueBody, shift,
  runPlayVitals, VITALS,
} from "../lib/playVitals.js";
import {
  decodeCsv, parseCsv, installsOf, campaignsOf, isoDay, monthOf, usersOf, channelsOf, bucketOf, propertyOf,
  runPlayGrowth, GROWTH, GROWTH_CONFIG,
} from "../lib/playGrowth.js";
import { reviewsAlert, vitalsAlerts, playDigest, digestAlert, rate, JOBS } from "../lib/adminAlerts.js";
import { fakeDb } from "./fakeDb.mjs";

const HOUR = 3_600_000;
const DAY = 24 * HOUR;
const NOW = Date.UTC(2026, 11, 18, 6, 47);
const EMAIL = "karalak-sa@karalak.iam.gserviceaccount.com";

/** A Google API stand-in: [routes] are [RegExp on "METHOD url", handler]; a handler may throw a GoogleError. */
function fakeApi(routes) {
  const calls = [];
  const answer = async (method, url, body) => {
    calls.push({ method, url, body });
    for (const [re, handler] of routes) if (re.test(`${method} ${url}`)) return handler({ method, url, body });
    throw new Error(`unexpected ${method} ${url}`);
  };
  return {
    calls,
    account: { client_email: EMAIL },
    json: (method, url, body) => answer(method, url, body),
    bytes: (url) => answer("GET", url),
  };
}

const denied = () => { throw new GoogleError(403, "PERMISSION_DENIED", "The caller does not have permission"); };

// ---------------------------------------------------------------- google.ts

test("the service account signs its own token request, for the scopes asked", () => {
  const { privateKey, publicKey } = generateKeyPairSync("rsa", { modulusLength: 2048 });
  const sa = { client_email: EMAIL, private_key: privateKey.export({ type: "pkcs8", format: "pem" }) };
  const jwt = jwtAssertion(sa, [SCOPES.play, SCOPES.vitals], NOW);
  const [h, c, sig] = jwt.split(".");
  const verify = createVerify("RSA-SHA256");
  verify.update(`${h}.${c}`);
  assert.ok(verify.verify(publicKey, Buffer.from(sig, "base64url")));
  const claims = JSON.parse(Buffer.from(c, "base64url").toString());
  assert.equal(claims.iss, EMAIL);
  assert.equal(claims.scope, `${SCOPES.play} ${SCOPES.vitals}`);
  assert.equal(claims.aud, "https://oauth2.googleapis.com/token");
  assert.equal(claims.exp - claims.iat, 3600);
});

test("the client fetches a token once, sends it, and turns Google's errors into GoogleError", async () => {
  const { privateKey } = generateKeyPairSync("rsa", { modulusLength: 2048 });
  const sa = { client_email: EMAIL, private_key: privateKey.export({ type: "pkcs8", format: "pem" }) };
  const seen = [];
  const fetchImpl = async (url, init) => {
    seen.push({ url, init });
    const reply = (status, body) => ({ status, ok: status < 300, text: async () => body, arrayBuffer: async () => Buffer.from(body) });
    if (url.includes("oauth2")) return reply(200, JSON.stringify({ access_token: "tok", expires_in: 3600 }));
    if (url.includes("/denied")) return reply(403, JSON.stringify({ error: { code: 403, status: "PERMISSION_DENIED", message: "nope", details: [{ reason: "SERVICE_DISABLED" }] } }));
    return reply(200, JSON.stringify({ ok: 1 }));
  };
  const client = new GoogleClient(sa, [SCOPES.play], fetchImpl, () => NOW);
  assert.deepEqual(await client.json("GET", "https://x.test/a"), { ok: 1 });
  assert.deepEqual(await client.json("POST", "https://x.test/b", { a: 1 }), { ok: 1 });
  assert.equal(seen.filter((s) => s.url.includes("oauth2")).length, 1, "one token for both calls");
  assert.equal(seen[1].init.headers.authorization, "Bearer tok");
  assert.equal(seen[2].init.body, JSON.stringify({ a: 1 }));
  await assert.rejects(client.json("GET", "https://x.test/denied"), (e) => e instanceof GoogleError && e.status === 403 && e.reason === "SERVICE_DISABLED" && e.message === "nope");
});

test("errors: who is not set up yet is told apart from what broke", () => {
  assert.equal(errorOf(400, JSON.stringify({ error: "invalid_grant", error_description: "Invalid JWT" })).reason, "invalid_grant");
  assert.equal(errorOf(500, "<html>").message, "<html>");
  assert.ok(setupHint(new GoogleError(403, "PERMISSION_DENIED", "")));
  assert.ok(setupHint(new GoogleError(401, "", "")));
  assert.ok(setupHint(new GoogleError(400, "invalid_grant", "")));
  assert.ok(!setupHint(new GoogleError(400, "INVALID_ARGUMENT", "")));
  assert.ok(!setupHint(new GoogleError(500, "", "")));
  assert.ok(!setupHint(new Error("x")));
  assert.equal(query({ a: 1, b: undefined, c: "", d: "x y" }), "?a=1&d=x%20y");
  assert.equal(query({}), "");
});

// ---------------------------------------------------------------- reviews: reading

const raw = (id, { stars = 5, text = "", original = "", lang = "", at = NOW - DAY, reply = null, replyAt = 0 } = {}) => ({
  reviewId: id,
  authorName: "Ayşe",
  comments: [
    { userComment: {
      text, originalText: original, starRating: stars, reviewerLanguage: lang || undefined,
      lastModified: { seconds: String(Math.floor(at / 1000)), nanos: 0 },
      device: "a52q", deviceMetadata: { productName: "a52q (Galaxy A52)" }, androidOsVersion: 34,
      appVersionCode: 120, appVersionName: "1.2.0", thumbsUpCount: 2,
    } },
    ...(reply ? [{ developerComment: { text: reply, lastModified: { seconds: String(Math.floor(replyAt / 1000)) } } }] : []),
  ],
});

test("a review from Play: title and body joined, translation kept apart, the reply read", () => {
  const r = parseReview(raw("gp:1", { stars: 4, text: "Güzel\tÇok güzel oyun", original: "Nice\tVery nice game", lang: "en_US", reply: "Thanks", replyAt: NOW }));
  assert.equal(r.text, "Güzel\nÇok güzel oyun");
  assert.equal(r.original, "Nice\nVery nice game");
  assert.equal(r.stars, 4);
  assert.equal(r.modified, Math.floor((NOW - DAY) / 1000) * 1000);
  assert.equal(r.appVersion, "1.2.0 (120)");
  assert.equal(r.device, "a52q (Galaxy A52)");
  assert.equal(r.reply, "Thanks");
  assert.ok(r.replied > 0);
  assert.equal(parseReview(raw("gp:2", { text: "\tSadece gövde" })).text, "Sadece gövde");
  assert.equal(parseReview({ reviewId: "x", comments: [] }), null);
  assert.equal(parseReview({}), null);
});

const mk = (o) => ({ id: "gp:1", author: "", stars: 5, text: "", original: "", deviceLang: "", modified: 1, appVersion: "", device: "", android: 0, thumbsUp: 0, reply: "", replied: 0, ...o });

test("the reply's language: what the review is written in, else the device's; unsure when neither says", () => {
  assert.equal(guessLanguage("Çok güzel bir oyun, bayıldım"), "tr");
  assert.equal(guessLanguage("Great game, love it"), "en");
  assert.equal(guessLanguage("Muito bom, mas trava às vezes"), "pt");
  assert.equal(guessLanguage("Me encanta este juego, es muy divertido"), "es");
  assert.equal(guessLanguage("Muy divertido"), "es");
  assert.equal(guessLanguage("👍👍"), null);
  assert.deepEqual(languageOf(mk({ text: "Harika", original: "Great game, love it", deviceLang: "tr_TR" })), { lang: "en", sure: true });
  assert.deepEqual(languageOf(mk({ text: "Top", deviceLang: "pt_BR" })), { lang: "pt", sure: true });
  assert.deepEqual(languageOf(mk({ text: "Çok iyi oyun", original: "Sehr gutes Spiel", deviceLang: "de_DE" })), { lang: "de", sure: true });
  assert.deepEqual(languageOf(mk({ text: "👍👍" })), { lang: "tr", sure: false });
});

test("what asks for a person: crashes, ads, payments, lost progress, wishes and buts, in each language", () => {
  const flags = (o) => flagsOf(mk(o));
  assert.deepEqual(flags({ text: "Çok güzel bir oyun, bayıldım" }), []);
  assert.deepEqual(flags({ text: "Reklamsız ve hatasız, sorunsuz bir oyun" }), [], "without ads, errors, problems: praise");
  assert.deepEqual(flags({ text: "Sürekli çöküyor" }), ["çökme/donma"]);
  assert.deepEqual(flags({ text: "Mükemmel ama para ödemeden altın alamıyorsun" }), ["ödeme", "olumsuz"]);
  assert.deepEqual(flags({ text: "Keşke daha çok kelime olsa" }), ["öneri"]);
  assert.deepEqual(flags({ text: "Altınlarım kayboldu" }), ["ilerleme kaybı"]);
  assert.deepEqual(flags({ text: "Çok iyi ama bazen donuyor", original: "Muito bom, mas trava às vezes", deviceLang: "pt_BR" }), ["çökme/donma", "olumsuz"]);
  assert.deepEqual(flags({ text: "Very addictive game!" }), [], "\"addictive\" is not \"add\"");
  assert.deepEqual(flags({ text: "Please add more words" }), ["öneri"]);
  assert.deepEqual(flags({ text: "Too many ads" }), ["reklam"]);
  assert.deepEqual(flags({ text: "Jogo muito legal para jogar com amigos" }), [], "\"para\" is \"for\" in Portuguese");
  assert.deepEqual(flags({ text: "Para mí es el mejor juego" }), []);
  assert.deepEqual(flags({ text: "Se cierra solo cada vez" }), ["çökme/donma"]);
  assert.equal(kindOf(5, []), "thanks");
  assert.equal(kindOf(3, []), "neutral");
  assert.equal(kindOf(5, ["öneri"]), "suggestion");
  assert.equal(kindOf(5, ["öneri", "reklam"]), "problem");
});

test("every reply exists in the four languages and fits Play's limit", () => {
  for (const [kind, byLang] of Object.entries(TEMPLATES)) {
    for (const lang of LANGS) {
      assert.ok(byLang[lang]?.length > 0, `${kind}/${lang}`);
      for (const t of byLang[lang]) {
        assert.ok(t.length <= MAX_REPLY, `${kind}/${lang} is ${t.length} characters`);
        assert.ok(!/[{}<>]/.test(t), `${kind}/${lang} has no placeholder or markup`);
      }
    }
  }
});

test("decide: happy reviews are thanked at once, the rest wait with a draft, settled ones stay settled", () => {
  const happy = mk({ id: "gp:a", text: "Çok güzel bir oyun, bayıldım" });
  const d = decide(happy, undefined, true);
  assert.equal(d.status, "replied");
  assert.ok(TEMPLATES.thanks.tr.includes(d.autoReply));
  assert.equal(decide(happy, undefined, true).autoReply, d.autoReply, "the same review gets the same reply");
  assert.deepEqual([decide(happy, undefined, false).status, decide(happy, undefined, false).reason], ["pending", "Otomatik yanıt kapalı"]);

  const low = decide(mk({ text: "Sürekli çöküyor", stars: 2 }), undefined, true);
  assert.equal(low.status, "pending");
  assert.equal(low.autoReply, undefined);
  assert.equal(low.draft, TEMPLATES.problem.tr[0]);
  assert.equal(low.reason, "çökme/donma");
  assert.equal(decide(mk({ text: "İdare eder", stars: 3 }), undefined, true).reason, "3 yıldız");

  const german = decide(mk({ text: "Çok iyi oyun", original: "Sehr gutes Spiel", deviceLang: "de_DE" }), undefined, true);
  assert.deepEqual([german.status, german.reason, german.draft], ["pending", "Dil: de (taslak İngilizce)", TEMPLATES.thanks.en.find((t) => t === german.draft)]);
  assert.equal(decide(mk({ text: "👍👍" }), undefined, true).reason, "Dili belli değil");

  // answered on Play (by the job or by hand in Play Console)
  assert.equal(decide(mk({ text: "Sürekli çöküyor", stars: 2, modified: 10, replied: 20, reply: "x" }), undefined, true).status, "replied");
  // ... and changed afterwards, still low: a second look
  const again = decide(mk({ text: "Hâlâ çöküyor", stars: 1, modified: 30, replied: 20, reply: "x" }), { status: "replied" }, true);
  assert.deepEqual([again.status, again.reason], ["pending", "Yanıttan sonra güncellendi"]);
  // what the panel decided
  for (const status of ["approved", "skipped", "failed", "replied"]) {
    assert.equal(decide(mk({ text: "Sürekli çöküyor", stars: 2 }), { status }, true).status, status);
  }
  // a waiting review that the reviewer turned happy gets its thank-you
  assert.equal(decide(happy, { status: "pending" }, true).status, "replied");
});

test("the week in figures", () => {
  const w = weekOf([mk({ stars: 5 }), mk({ stars: 4, replied: 1 }), mk({ stars: 1 })]);
  assert.deepEqual(w, { count: 3, avg: 3.3, stars: [1, 0, 0, 1, 1], replied: 1 });
  assert.deepEqual(weekOf([]), { count: 0, avg: 0, stars: [0, 0, 0, 0, 0], replied: 0 });
});

// ---------------------------------------------------------------- reviews: the job

function playWorld(list, { replyFails = null } = {}) {
  const replies = [];
  const api = fakeApi([
    [/^GET .*\/reviews\?/, ({ url }) => {
      assert.match(url, /translationLanguage=tr/);
      assert.match(url, /maxResults=100/);
      return { reviews: list() };
    }],
    [/^POST .*\/reviews\/[^/]+:reply$/, ({ url, body }) => {
      if (replyFails) replyFails(url);
      const id = decodeURIComponent(url.match(/reviews\/([^/]+):reply$/)[1]);
      replies.push({ id, text: body.replyText });
      return { result: { replyText: body.replyText, lastEdited: { seconds: String(NOW / 1000) } } };
    }],
  ]);
  return { api, replies };
}

const week = () => [
  raw("gp:happy", { stars: 5, text: "Çok güzel bir oyun, bayıldım", at: NOW - 5 * HOUR }),
  raw("gp:crash", { stars: 2, text: "Sürekli çöküyor", at: NOW - 2 * HOUR }),
  raw("gp:pt", { stars: 5, text: "Çok iyi ama bazen donuyor", original: "Muito bom, mas trava às vezes", lang: "pt_BR", at: NOW - 3 * HOUR }),
  raw("gp:en", { stars: 4, text: "Harika oyun, çok seviyorum", original: "Great game, love it", lang: "en_US", at: NOW - 4 * HOUR }),
  raw("gp:done", { stars: 5, text: "Süper", at: NOW - 3 * DAY, reply: "Teşekkürler!", replyAt: NOW - 2 * DAY }),
  raw("gp:de", { stars: 5, text: "Çok iyi oyun", original: "Sehr gutes Spiel", lang: "de_DE", at: NOW - 6 * HOUR }),
];

test("a first run thanks the happy reviews, keeps the rest for the panel and remembers what it saw", async () => {
  const db = fakeDb();
  const { api, replies } = playWorld(week);
  const run = await runPlayReviews(db, NOW, api);
  assert.deepEqual(run, { fetched: 6, changed: 6, posted: 2, pending: 3, setupNeeded: false });
  assert.deepEqual(replies.map((r) => r.id).sort(), ["gp:en", "gp:happy"]);
  assert.ok(TEMPLATES.thanks.en.includes(replies.find((r) => r.id === "gp:en").text), "in the review's own language");
  const doc = (id) => db.store.get(`${REVIEWS}/${id}`);
  assert.deepEqual([doc("gp:happy").status, doc("gp:happy").auto], ["replied", true]);
  assert.equal(doc("gp:crash").status, "pending");
  assert.deepEqual(doc("gp:crash").flags, ["çökme/donma"]);
  assert.equal(doc("gp:crash").draft, TEMPLATES.problem.tr[0]);
  assert.equal(doc("gp:pt").status, "pending");
  assert.equal(doc("gp:pt").lang, "pt");
  assert.equal(doc("gp:pt").draft, TEMPLATES.problem.pt[0]);
  assert.deepEqual([doc("gp:done").status, doc("gp:done").reply], ["replied", "Teşekkürler!"]);
  assert.equal(doc("gp:de").status, "pending");
  const s = db.store.get(SUMMARY);
  assert.equal(s.account, EMAIL);
  assert.equal(s.setup, null);
  assert.equal(s.pending, 3);
  assert.equal(Object.keys(s.known).length, 6);
  assert.deepEqual(s.newest.map((n) => n.id), ["gp:crash", "gp:pt", "gp:de"], "the newest first");
  assert.equal(s.week.count, 6);
});

test("the next hour reads almost nothing, and posts what the developer approved", async () => {
  const db = fakeDb();
  const { api, replies } = playWorld(week);
  await runPlayReviews(db, NOW, api);
  replies.length = 0;
  await db.doc(`${REVIEWS}/gp:crash`).update({ status: "approved", replyText: "  Çok üzgünüz, düzelttik!  " });
  const reads = db.stats.reads;
  const run = await runPlayReviews(db, NOW + HOUR, api);
  assert.deepEqual(replies, [{ id: "gp:crash", text: "Çok üzgünüz, düzelttik!" }]);
  assert.equal(run.changed, 0, "nothing changed on Play: no review document is read");
  assert.ok(db.stats.reads - reads <= 10, `read ${db.stats.reads - reads}`);
  const crash = db.store.get(`${REVIEWS}/gp:crash`);
  assert.deepEqual([crash.status, crash.reply, crash.repliedAt], ["replied", "Çok üzgünüz, düzelttik!", NOW + HOUR]);
  const s = db.store.get(SUMMARY);
  assert.equal(s.pending, 2);
  assert.deepEqual(s.newest.map((n) => n.id), ["gp:pt", "gp:de"], "an answered review drops out of the alert");
});

test("a review changed by its writer is looked at again; the switch holds the thank-yous back", async () => {
  const db = fakeDb({ [SETTINGS]: { autoReply: false } });
  let list = week();
  const { api, replies } = playWorld(() => list);
  await runPlayReviews(db, NOW, api);
  assert.equal(replies.length, 0, "automatic replies switched off");
  assert.equal(db.store.get(`${REVIEWS}/gp:happy`).reason, "Otomatik yanıt kapalı");
  // the crash got fixed: two stars become five
  list = list.map((r) => (r.reviewId === "gp:crash" ? raw("gp:crash", { stars: 5, text: "Düzeldi, harika bir oyun", at: NOW + 10 * 60_000 }) : r));
  await db.doc(SETTINGS).set({ autoReply: true });
  await runPlayReviews(db, NOW + HOUR, api);
  assert.deepEqual(replies.map((r) => r.id), ["gp:crash"], "only the changed one: the others were settled as waiting");
  assert.equal(db.store.get(`${REVIEWS}/gp:crash`).status, "replied");
  assert.equal(db.store.get(`${REVIEWS}/gp:crash`).stars, 5);
});

test("Play refusing the account is a setup card, not a failed job", async () => {
  const db = fakeDb();
  const api = fakeApi([[/^GET /, denied]]);
  const run = await runPlayReviews(db, NOW, api);
  assert.equal(run.setupNeeded, true);
  const s = db.store.get(SUMMARY);
  assert.equal(s.setup.needed, true);
  assert.match(s.setup.error, /^403 PERMISSION_DENIED/);
  assert.equal(s.account, EMAIL);
});

test("without the reply permission the thank-yous wait, and Play is asked again only after six hours", async () => {
  const db = fakeDb();
  let refuse = true;
  const { api, replies } = playWorld(week, { replyFails: () => { if (refuse) denied(); } });
  await runPlayReviews(db, NOW, api);
  assert.equal(replies.length, 0);
  const s = db.store.get(SUMMARY);
  assert.deepEqual([s.setup.needed, s.setup.replyOnly], [true, true]);
  assert.equal(s.replyBlockedUntil, NOW + 6 * HOUR);
  assert.equal(db.store.get(`${REVIEWS}/gp:happy`), undefined, "not stored: tried again later");
  assert.equal(db.store.get(`${REVIEWS}/gp:crash`).status, "pending", "the rest is stored as usual");
  refuse = false;
  await runPlayReviews(db, NOW + HOUR, api);
  assert.equal(api.calls.filter((c) => c.method === "POST").length, 1, "only the one refused try within the six hours");
  await runPlayReviews(db, NOW + 7 * HOUR, api);
  assert.deepEqual(replies.map((r) => r.id).sort(), ["gp:en", "gp:happy"]);
  assert.equal(db.store.get(SUMMARY).setup, null);
});

test("a reply Play rejects is marked failed with its reason, the job goes on", async () => {
  const db = fakeDb({ [`${REVIEWS}/gp:old`]: { status: "approved", replyText: "Merhaba" } });
  const { api } = playWorld(() => [], { replyFails: () => { throw new GoogleError(400, "INVALID_ARGUMENT", "Review not found"); } });
  await runPlayReviews(db, NOW, api);
  const d = db.store.get(`${REVIEWS}/gp:old`);
  assert.equal(d.status, "failed");
  assert.match(d.error, /Review not found/);
  assert.equal(db.store.get(SUMMARY).failed, 1);
});

test("a fingerprint is the review's and its reply's last change", () => {
  assert.equal(fingerprint(mk({ modified: 5, replied: 7 })), "5:7");
});

// ---------------------------------------------------------------- vitals

const day = (y, m, d) => ({ year: y, month: m, day: d, timeZone: { id: "America/Los_Angeles" } });
const metricRow = (d, values) => ({
  aggregationPeriod: "DAILY",
  startTime: d,
  metrics: Object.entries(values).map(([metric, value]) => ({ metric, decimalValue: { value: String(value) } })),
});

test("Play's daily figures: freshness, timeline and rows", () => {
  const set = { name: "apps/x/crashRateMetricSet", freshnessInfo: { freshnesses: [
    { aggregationPeriod: "HOURLY", latestEndTime: { year: 2026, month: 12, day: 18, hours: 3 } },
    { aggregationPeriod: "DAILY", latestEndTime: day(2026, 12, 16) },
  ] } };
  assert.deepEqual(latestDaily(set), { year: 2026, month: 12, day: 16 });
  assert.equal(latestDaily({}), null);
  const t = timeline({ year: 2026, month: 3, day: 2 }, 30);
  assert.deepEqual(t.startTime, { year: 2026, month: 1, day: 31, timeZone: { id: "America/Los_Angeles" } });
  assert.deepEqual(t.endTime, { year: 2026, month: 3, day: 2, timeZone: { id: "America/Los_Angeles" } });
  assert.equal(t.aggregationPeriod, "DAILY");
  assert.deepEqual(shift({ year: 2026, month: 12, day: 31 }, 1), { year: 2027, month: 1, day: 1 });
  const rows = parseRows([
    metricRow(day(2026, 12, 15), { crashRate: 0.02, userPerceivedCrashRate: 0.012, userPerceivedCrashRate28dUserWeighted: 0.011, distinctUsers: 900 }),
    metricRow(day(2026, 12, 14), { crashRate: 0.01, userPerceivedCrashRate: 0.008, distinctUsers: 1000 }),
  ], "crash");
  assert.deepEqual(rows.map((r) => r.d), ["2026-12-14", "2026-12-15"]);
  assert.deepEqual(rows[1], { d: "2026-12-15", rate: 0.02, perceived: 0.012, perceived28: 0.011, users: 900 });
  assert.equal(latestRate(rows), 0.011);
  // without the 28-day figure: the user-weighted mean
  assert.equal(latestRate(rows.map((r) => ({ ...r, perceived28: null }))), (0.008 * 1000 + 0.012 * 900) / 1900);
  assert.equal(latestRate([]), null);
  assert.equal(parseRows(undefined, "anr").length, 0);
});

test("an error issue: its type, counts and versions; the worst ones are worth an issue", () => {
  const i = parseIssue({
    name: "apps/com.sualtikasifi.cizimhafiza/errorIssues/abc123", type: "APPLICATION_NOT_RESPONDING",
    cause: "Input dispatching timed out", location: "com.sualtikasifi.cizimhafiza.MainActivity",
    errorReportCount: "12", distinctUsers: "4", lastErrorReportTime: "2026-12-17T10:00:00Z",
    firstAppVersion: { versionCode: "110" }, lastAppVersion: { versionCode: "120" },
    firstOsVersion: { apiLevel: "29" }, lastOsVersion: { apiLevel: "34" }, issueUri: "https://play.google.com/console/x",
  });
  assert.deepEqual([i.id, i.type, i.reports, i.users, i.firstVersion, i.lastVersion, i.apiLevels], ["abc123", "ANR", 12, 4, "110", "120", "29–34"]);
  assert.equal(i.lastAt, Date.UTC(2026, 11, 17, 10));
  assert.ok(worthFiling(i));
  assert.ok(!worthFiling({ ...i, users: 1, reports: 2 }), "one player once: not yet");
  assert.ok(!worthFiling({ ...i, type: "OTHER" }));
  assert.match(issueTitle(i), /^Play donma \(ANR\): Input dispatching timed out · com\.sualtikasifi/);
  const body = issueBody({ ...i, cause: "a|b" }, "7d");
  assert.match(body, /\| Etkilenen oyuncu \| 4 \|/);
  assert.match(body, /a\\\|b/, "a bar in the text does not break the table");
  assert.match(body, /https:\/\/play\.google\.com\/console\/x/);
  assert.equal(parseIssue({}), null);
});

test("the search window is whole UTC hours, seven days back", () => {
  const p = intervalParams(Date.UTC(2026, 11, 18, 6, 47), 7);
  assert.deepEqual(
    [p["interval.startTime.year"], p["interval.startTime.month"], p["interval.startTime.day"], p["interval.startTime.hours"]],
    [2026, 12, 11, 6],
  );
  assert.deepEqual([p["interval.endTime.day"], p["interval.endTime.hours"], p["interval.endTime.timeZone.id"]], [18, 6, "UTC"]);
});

function vitalsApi({ crash = 0.005, anr = 0.001, issues = [], badWindow = false, noTwentyEight = false } = {}) {
  const set = { freshnessInfo: { freshnesses: [{ aggregationPeriod: "DAILY", latestEndTime: day(2026, 12, 17) }] } };
  return fakeApi([
    [/^GET .*\/(crash|anr)RateMetricSet$/, () => set],
    [/^POST .*\/(crash|anr)RateMetricSet:query$/, ({ url, body }) => {
      const k = url.includes("crash") ? "Crash" : "Anr";
      if (noTwentyEight && body.metrics.some((m) => m.endsWith("28dUserWeighted"))) throw new GoogleError(400, "INVALID_ARGUMENT", "unknown metric");
      assert.deepEqual(body.timelineSpec.endTime, day(2026, 12, 17));
      const v = k === "Crash" ? crash : anr;
      return { rows: [metricRow(day(2026, 12, 16), { [`${k.toLowerCase()}Rate`]: v * 1.5, [`userPerceived${k}Rate`]: v, ...(noTwentyEight ? {} : { [`userPerceived${k}Rate28dUserWeighted`]: v }), distinctUsers: 800 })] };
    }],
    [/^GET .*\/errorIssues:search/, ({ url }) => {
      if (badWindow && url.includes("interval.")) throw new GoogleError(400, "INVALID_ARGUMENT", "interval out of range");
      const type = decodeURIComponent(url).match(/errorIssueType = (\w+)/)[1];
      return { errorIssues: issues.filter((i) => (i.type === "CRASH") === (type === "CRASH")) };
    }],
  ]);
}

const issue = (id, type, reports, users) => ({
  name: `apps/com.sualtikasifi.cizimhafiza/errorIssues/${id}`, type, cause: `Cause ${id}`, location: `Where ${id}`,
  errorReportCount: String(reports), distinctUsers: String(users), lastErrorReportTime: "2026-12-17T10:00:00Z",
});

test("the nightly vitals: rates, the worst issues, and a GitHub issue for each new bad one, once", async () => {
  const db = fakeDb();
  const opened = [];
  const file = async (title, body) => { opened.push({ title, body }); return { number: 100 + opened.length, url: `https://github.com/x/y/issues/${100 + opened.length}` }; };
  const api = vitalsApi({ crash: 0.0123, issues: [issue("a", "CRASH", 40, 9), issue("b", "CRASH", 3, 1), issue("c", "APPLICATION_NOT_RESPONDING", 7, 3), issue("d", "CRASH", 6, 2)] });
  const run = await runPlayVitals(db, NOW, api, file);
  assert.deepEqual(run, { setupNeeded: false, filed: 2, errors: [] });
  assert.deepEqual(opened.map((o) => o.title.split(":")[1].trim()), ["Cause a · Where a", "Cause c · Where c"], "the two worst; b hit one player twice");
  const s = db.store.get(VITALS);
  assert.equal(s.crash.latest, 0.0123);
  assert.equal(s.anr.latest, 0.001);
  assert.equal(s.crash.end, "2026-12-17");
  assert.deepEqual(s.issues.map((i) => [i.id, i.filed ?? null]), [["a", 101], ["c", 102], ["d", null], ["b", null]]);
  assert.deepEqual(s.newFiled.map((f) => f.number), [101, 102]);
  assert.equal(s.window, "7d");

  // the next night: d is now the worst unfiled one; a and c are not opened again
  opened.length = 0;
  await runPlayVitals(db, NOW + DAY, api, file);
  assert.deepEqual(opened.map((o) => o.title.split(":")[1].trim()), ["Cause d · Where d"]);
  assert.deepEqual(db.store.get(VITALS).newFiled.map((f) => f.number), [101], "numbered from this test's counter");

  // switched off in the panel
  await db.doc(SETTINGS).set({ fileIssues: false });
  opened.length = 0;
  await runPlayVitals(fakeDb({ [SETTINGS]: { fileIssues: false } }), NOW, api, file);
  assert.equal(opened.length, 0);
});

test("vitals fall back when Play does not take the 28-day metric or the week's window", async () => {
  const db = fakeDb();
  const api = vitalsApi({ noTwentyEight: true, badWindow: true, issues: [issue("a", "CRASH", 40, 9)] });
  await runPlayVitals(db, NOW, api, null);
  const s = db.store.get(VITALS);
  assert.equal(s.crash.latest, 0.005, "the mean of the days");
  assert.equal(s.window, "24h");
  assert.equal(s.issues.length, 1);
});

test("vitals: refused is a setup card; a real fault fails the job after keeping what it got", async () => {
  const db = fakeDb();
  const run = await runPlayVitals(db, NOW, fakeApi([[/./, denied]]), null);
  assert.equal(run.setupNeeded, true);
  assert.equal(db.store.get(VITALS).setup.needed, true);

  const broken = fakeApi([
    [/^GET .*RateMetricSet$/, () => ({})],
    [/^POST .*:query$/, () => ({ rows: [] })],
    [/errorIssues:search/, () => { throw new GoogleError(500, "INTERNAL", "backend"); }],
  ]);
  await assert.rejects(runPlayVitals(db, NOW, broken, null), /hata listesi: 500 INTERNAL: backend/);
  assert.deepEqual(db.store.get(VITALS).errors, ["hata listesi: 500 INTERNAL: backend"]);
});

// ---------------------------------------------------------------- growth

const utf16 = (text) => Buffer.concat([Buffer.from([0xff, 0xfe]), Buffer.from(text, "utf16le")]);

test("Play's reports: UTF-16, quoted CSV, renamed columns", () => {
  assert.equal(decodeCsv(utf16("Date,A\n")), "Date,A\n");
  assert.equal(decodeCsv(Buffer.from("\ufeffx", "utf8")), "x");
  const be = Buffer.from("ab", "utf16le"); be.swap16();
  assert.equal(decodeCsv(Buffer.concat([Buffer.from([0xfe, 0xff]), be])), "ab");
  assert.deepEqual(parseCsv('a,"b, c","d ""e"""\r\n1,2,3\n\n'), [["a", "b, c", 'd "e"'], ["1", "2", "3"]]);
  assert.equal(isoDay("2026-12-07"), "2026-12-07");
  assert.equal(isoDay("Dec 7, 2026"), "2026-12-07");
  assert.equal(isoDay("soon"), "");

  const overview = parseCsv([
    "Date,Package Name,Daily Device Installs,Daily Device Uninstalls,Daily User Installs,Daily User Uninstalls,Active Device Installs",
    "2026-12-01,com.sualtikasifi.cizimhafiza,50,10,45,9,1200",
    "2026-12-02,com.sualtikasifi.cizimhafiza,60,12,55,11,1240",
  ].join("\n"));
  const parsed = installsOf(overview);
  assert.deepEqual(parsed.days, [{ d: "2026-12-01", installs: 45, uninstalls: 9, active: 1200 }, { d: "2026-12-02", installs: 55, uninstalls: 11, active: 1240 }]);
  assert.deepEqual(parsed.columns, { installs: "Daily User Installs", uninstalls: "Daily User Uninstalls", active: "Active Device Installs" });
  // the country report: a row a country, summed
  const country = installsOf(parseCsv("Date,Package Name,Country,Install events,Uninstall events\n2026-12-01,x,TR,30,5\n2026-12-01,x,BR,20,2\n"));
  assert.deepEqual(country.days, [{ d: "2026-12-01", installs: 50, uninstalls: 7, active: 0 }]);
  assert.deepEqual(installsOf([]), { days: [], columns: {} });
});

test("store listing acquisitions by UTM campaign and traffic source", () => {
  const rows = parseCsv([
    "Date,Package name,Traffic source,Search term,UTM source,UTM campaign,Store listing acquisitions,Store listing visitors,Store listing conversion rate",
    "2026-12-01,x,Google Play search,karalak,,,30,60,50%",
    "2026-12-01,x,Third-party referrals,,tiktok,hafiza_testi,12,40,30%",
    "2026-12-02,x,Third-party referrals,,tiktok,hafiza_testi,8,20,40%",
    "2026-12-02,x,Third-party referrals,,youtube,ciz_bil,5,10,50%",
    "2026-11-01,x,Third-party referrals,,tiktok,old,99,99,100%",
  ].join("\n"));
  const r = campaignsOf(rows, "2026-11-20");
  assert.deepEqual(r.campaigns, [
    { campaign: "hafiza_testi", source: "tiktok", acquisitions: 20, visitors: 60 },
    { campaign: "ciz_bil", source: "youtube", acquisitions: 5, visitors: 10 },
  ]);
  assert.deepEqual(r.sources.map((s) => [s.source, s.acquisitions]), [["Google Play search", 30], ["Third-party referrals", 25]]);
});

test("Google Analytics: users a day by platform, and where new users came from", () => {
  const days = usersOf({ rows: [
    { dimensionValues: [{ value: "20261217" }, { value: "Android" }], metricValues: [{ value: "300" }, { value: "40" }] },
    { dimensionValues: [{ value: "20261217" }, { value: "web" }], metricValues: [{ value: "50" }, { value: "10" }] },
    { dimensionValues: [{ value: "20261216" }, { value: "Android" }], metricValues: [{ value: "280" }, { value: "35" }] },
    { dimensionValues: [{ value: "(other)" }, { value: "web" }], metricValues: [{ value: "1" }, { value: "1" }] },
  ] });
  assert.deepEqual(days, [
    { d: "2026-12-16", active: 280, newUsers: 35, android: 280, web: 0 },
    { d: "2026-12-17", active: 350, newUsers: 50, android: 300, web: 50 },
  ]);
  assert.deepEqual(channelsOf({ rows: [
    { dimensionValues: [{ value: "tiktok" }, { value: "social" }, { value: "hafiza_testi" }], metricValues: [{ value: "25" }] },
    { dimensionValues: [{ value: "(direct)" }, { value: "(none)" }, { value: "(direct)" }], metricValues: [{ value: "0" }] },
  ] }), [{ source: "tiktok", medium: "social", campaign: "hafiza_testi", newUsers: 25 }]);
  assert.equal(monthOf(Date.UTC(2026, 0, 15), 1), "202512");
  assert.equal(monthOf(Date.UTC(2026, 11, 18)), "202612");
  assert.equal(bucketOf("gs://pubsite_prod_rev_01234567890987654321/stats/installs/"), "pubsite_prod_rev_01234567890987654321");
  assert.equal(bucketOf("pubsite_prod_0123456789"), "pubsite_prod_0123456789");
  assert.equal(bucketOf("my-bucket"), "");
  assert.equal(propertyOf("properties/123456789"), "123456789");
  assert.equal(propertyOf(" 123456789 "), "123456789");
  assert.equal(propertyOf("G-ABC123"), "");
});

test("the nightly growth run reads both months' reports and Analytics, missing files and all", async () => {
  const bucket = "pubsite_prod_rev_0123456789";
  const db = fakeDb({ [GROWTH_CONFIG]: { playBucket: `gs://${bucket}/stats/installs/`, ga4Property: "properties/987654321" } });
  const header = "Date,Package Name,Daily User Installs,Daily User Uninstalls,Active Device Installs";
  const files = {
    [`stats/installs/installs_com.sualtikasifi.cizimhafiza_202611_overview.csv`]: utf16(`${header}\n2026-11-10,x,1,1,1\n2026-11-25,x,40,8,1000\n`),
    [`stats/installs/installs_com.sualtikasifi.cizimhafiza_202612_country.csv`]: utf16(`Date,Package Name,Country,Daily User Installs,Daily User Uninstalls\n2026-12-15,x,TR,30,5\n2026-12-15,x,BR,15,1\n`),
    [`stats/store_performance/store_performance_com.sualtikasifi.cizimhafiza_202612_traffic_source.csv`]: utf16(
      "Date,Package name,Traffic source,Search term,UTM source,UTM campaign,Store listing acquisitions,Store listing visitors\n2026-12-15,x,Third-party referrals,,tiktok,hafiza_testi,9,30\n"),
  };
  const api = fakeApi([
    [/^GET https:\/\/storage\.googleapis\.com\//, ({ url }) => {
      assert.ok(url.includes(`/b/${bucket}/o/`));
      const path = decodeURIComponent(url.match(/\/o\/([^?]+)\?alt=media$/)[1]);
      if (files[path]) return files[path];
      throw new GoogleError(404, "notFound", "No such object");
    }],
    [/^POST https:\/\/analyticsdata\.googleapis\.com\/v1beta\/properties\/987654321:runReport$/, ({ body }) => (
      body.dimensions[0].name === "date"
        ? { rows: [{ dimensionValues: [{ value: "20261217" }, { value: "Android" }], metricValues: [{ value: "300" }, { value: "40" }] }] }
        : { rows: [{ dimensionValues: [{ value: "tiktok" }, { value: "social" }, { value: "hafiza_testi" }], metricValues: [{ value: "25" }] }] }
    )],
  ]);
  api.bytes = async (url) => {
    api.calls.push({ method: "GET", url });
    const path = decodeURIComponent(url.match(/\/o\/([^?]+)\?alt=media$/)[1]);
    if (files[path]) return files[path];
    throw new GoogleError(404, "notFound", "No such object");
  };
  const run = await runPlayGrowth(db, NOW, api);
  assert.deepEqual(run, { play: "ok", ga4: "ok", errors: [] });
  const s = db.store.get(GROWTH);
  assert.deepEqual(s.play.days, [{ d: "2026-11-25", installs: 40, uninstalls: 8, active: 1000 }, { d: "2026-12-15", installs: 45, uninstalls: 6, active: 0 }],
    "the last 30 days, the country report summed where there is no overview");
  assert.deepEqual(s.play.campaigns, [{ campaign: "hafiza_testi", source: "tiktok", acquisitions: 9, visitors: 30 }]);
  assert.equal(s.play.bucket, bucket);
  assert.deepEqual(s.ga4.days, [{ d: "2026-12-17", active: 300, newUsers: 40, android: 300, web: 0 }]);
  assert.equal(s.ga4.channels[0].campaign, "hafiza_testi");
  assert.equal(s.account, EMAIL);
});

test("growth: nothing set is nothing asked; a refused half is a setup card for that half", async () => {
  const empty = fakeDb();
  const api = fakeApi([]);
  assert.deepEqual(await runPlayGrowth(empty, NOW, api), { play: "off", ga4: "off", errors: [] });
  assert.equal(api.calls.length, 0);
  assert.deepEqual([empty.store.get(GROWTH).play, empty.store.get(GROWTH).ga4], [null, null]);

  const db = fakeDb({ [GROWTH_CONFIG]: { playBucket: "pubsite_prod_rev_1", ga4Property: "12345" } });
  const half = fakeApi([[/storage\.googleapis/, () => Buffer.from("")], [/analyticsdata/, denied]]);
  const run = await runPlayGrowth(db, NOW, half);
  assert.deepEqual([run.play, run.ga4], ["ok", "setup"]);
  assert.equal(db.store.get(GROWTH).ga4.setup.needed, true);
});

// ---------------------------------------------------------------- alerts and digest

test("the phone hears of waiting reviews, rates over Google's limits and new crash issues", () => {
  const reviews = { lastRunAt: NOW - 10 * 60_000, pending: 4, newest: [{ id: "gp:crash", stars: 2, text: "Sürekli\nçöküyor" }, { id: "gp:pt", stars: 5, text: "Çok iyi ama" }] };
  const a = reviewsAlert(reviews, NOW);
  assert.equal(a.key, "reviews-gp:crash");
  assert.equal(a.title, "Play: 4 yorum yanıt bekliyor");
  assert.equal(a.body, "★★ Sürekli çöküyor\n★★★★★ Çok iyi ama\nToplam 4 yorum bekliyor.");
  assert.equal(a.tab, "PlayReviews");
  assert.equal(reviewsAlert({ ...reviews, lastRunAt: NOW - 4 * HOUR }, NOW), null, "an old run says nothing");
  assert.equal(reviewsAlert({ ...reviews, pending: 0 }, NOW), null);
  assert.equal(reviewsAlert(undefined, NOW), null);

  const vitals = { lastRunAt: NOW - 3 * HOUR, crash: { latest: 0.0123 }, anr: { latest: 0.001 }, newFiled: [{ id: "a", number: 101, title: "Play çökme: X" }] };
  const v = vitalsAlerts(vitals, NOW);
  assert.deepEqual(v.map((x) => x.key), ["vitals-crash", "vitals-filed-101"]);
  assert.match(v[0].body, /%1,23; Google'ın sınırı %1,09/);
  assert.equal(v[1].body, "#101 Play çökme: X");
  assert.deepEqual(vitalsAlerts({ ...vitals, lastRunAt: NOW - 2 * DAY }, NOW), []);
  assert.equal(rate(0.0047), "%0,47");
  for (const name of ["play-reviews", "play-vitals", "play-growth"]) assert.ok(JOBS[name], name);
});

test("the morning digest carries the Play lines", () => {
  const play = playDigest(
    { lastRunAt: NOW - HOUR, pending: 2, week: { count: 12, avg: 4.3 }, setup: null },
    { lastRunAt: NOW - 6 * HOUR, crash: { latest: 0.0031 }, anr: { latest: 0.0012 } },
    { lastRunAt: NOW - 6 * HOUR, play: { days: [{ d: "2026-12-15", installs: 45, uninstalls: 6 }] }, ga4: { days: [{ d: "2026-12-17", active: 340, newUsers: 45 }] } },
    NOW,
  );
  assert.deepEqual(play.reviews, { pending: 2, count: 12, avg: 4.3 });
  const d = digestAlert({ day: "2026-12-17", days: [], pending: { queue: 0, daily: 0, reports: 0, feedback: 0 }, econOpen: null, problems: [], ...play }, NOW);
  assert.match(d.body, /Play 15 Aralık: 45 yükleme, 6 kaldırma · Analytics 17 Aralık: 340 aktif, 45 yeni kullanıcı/);
  assert.match(d.body, /Bekleyen: 2 Play yorumu/);
  assert.match(d.body, /Play yorumları \(7 gün\): 12 yorum, ortalama 4,3 yıldız/);
  assert.match(d.body, /^Çökme %0,31 · ANR %0,12 \(28 gün; sınır %1,09 \/ %0,47\)$/m);

  const stale = playDigest({ lastRunAt: NOW - 3 * DAY }, undefined, { lastRunAt: NOW, ga4: { days: [{ d: "2026-12-10", active: 1, newUsers: 1 }] } }, NOW);
  assert.deepEqual(stale, { reviews: null, vitals: null, growth: { play: null, ga4: null } });
  const quiet = digestAlert({ day: "2026-12-17", days: [], pending: { queue: 0, daily: 0, reports: 0, feedback: 0 }, econOpen: null, problems: [], reviews: null, vitals: { crash: 0.02, anr: null }, growth: null }, NOW);
  assert.match(quiet.body, /Dikkat, Çökme %2,00 · ANR \?/);
});
