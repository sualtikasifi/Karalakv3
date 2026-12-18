// Duel push notifications on a free Cloudflare Worker cron, replacing the GitHub Actions cron (which GitHub delays by hours).
// Same job as functions/src/duelPush.ts: find duels nobody was told about, send a data-only FCM push, stamp the document.
// Talks to Firestore and FCM over REST with the Firebase service account (secret FIREBASE_SERVICE_ACCOUNT); no dependencies.
import { accessToken, decode, SUBREQUEST_BUDGET } from "./google.js";
import { runProcessAdminCommands, recordRun } from "./admin.js";

/** A duel older than this when the job finally sees it is no longer news: stamped as done without a push. */
export const DUEL_PUSH_WINDOW_MS = 6 * 3_600_000;

/** Fetches one push costs: the token (the device document, then the profile), the FCM send and the stamp. */
const PUSH_COST = 4;

/** The cron that runs the panel's commands; the other one runs the duel pushes. */
export const ADMIN_CRON = "2,7,12,17,22,27,32,37,42,47,52,57 * * * *";

/**
 * Pure: the planned pushes this run can afford, oldest first (the closest to going stale); the rest wait five minutes. A
 * push that goes out costs [PUSH_COST] fetches, one only stamped costs one.
 */
export function withinBudget(planned, budget = SUBREQUEST_BUDGET - 2) {
  const out = [];
  let left = budget;
  for (const p of [...planned].sort((a, b) => a.at - b.at)) {
    const cost = p.send ? PUSH_COST : 1;
    if (cost > left) break;
    left -= cost;
    out.push(p);
  }
  return out;
}

const text = (v) => (typeof v === "string" ? v.trim().slice(0, 40) : "");
const num = (v) => (typeof v === "number" && Number.isFinite(v) ? v : 0);

/** Pure: what to do with pending duels without `pushedAt` (waiting) and completed ones without `resultPushedAt` (played). */
export function planDuelPushes(waiting, played, nowMs) {
  const cutoff = nowMs - DUEL_PUSH_WINDOW_MS;
  const out = [];
  for (const { id, data } of waiting) {
    const opponent = text(data.opponentUid);
    const name = text(data.challengerName);
    out.push({
      duelId: id, toUid: opponent, fromNickname: name, type: "duel", stamp: "pushedAt", at: num(data.createdAt),
      send: !!opponent && !!name && data.status !== "COMPLETE" && num(data.createdAt) >= cutoff,
    });
  }
  for (const { id, data } of played) {
    const challenger = text(data.challengerUid);
    const name = text(data.opponentName);
    out.push({
      duelId: id, toUid: challenger, fromNickname: name, type: "duel_result", stamp: "resultPushedAt", at: num(data.completedAt),
      send: !!challenger && !!name && num(data.completedAt) >= cutoff,
    });
  }
  return out;
}

/** Firestore REST value → plain JS value (only the kinds a duel header holds). */
export function plain(v) {
  if (!v) return undefined;
  if ("stringValue" in v) return v.stringValue;
  if ("integerValue" in v) return Number(v.integerValue);
  if ("doubleValue" in v) return v.doubleValue;
  return undefined;
}

const FIELDS = ["challengerUid", "challengerName", "opponentUid", "opponentName", "status", "createdAt", "completedAt"];

/**
 * The query for duels in [status] whose [marker] is still null. Firestore's REST API does not match `EQUAL` with a `nullValue`
 * (it answers with nothing, even for a stored null: no push ever went out because of that); a null test is the unary filter IS_NULL.
 */
export function owedQuery(status, marker) {
  return {
    from: [{ collectionId: "duels" }],
    where: { compositeFilter: { op: "AND", filters: [
      { fieldFilter: { field: { fieldPath: "status" }, op: "EQUAL", value: { stringValue: status } } },
      { unaryFilter: { op: "IS_NULL", field: { fieldPath: marker } } },
    ] } },
    select: { fields: FIELDS.map((fieldPath) => ({ fieldPath })) },
    limit: 200,
  };
}

async function owedDuels(api, auth, status, marker) {
  const res = await fetch(`${api}:runQuery`, {
    method: "POST", headers: auth,
    body: JSON.stringify({ structuredQuery: owedQuery(status, marker) }),
  });
  if (!res.ok) throw new Error(`query ${status} ${res.status}: ${await res.text()}`);
  return (await res.json()).filter((r) => r.document).map((r) => {
    const data = {};
    for (const [k, v] of Object.entries(r.document.fields ?? {})) data[k] = plain(v);
    return { id: r.document.name.split("/").pop(), data };
  });
}

async function tokenOf(api, auth, uid) {
  for (const path of [`users/${uid}/private/device`, `users/${uid}`]) {
    const res = await fetch(`${api}/${path}`, { headers: auth });
    if (!res.ok) continue; // 404 = no such document
    const t = (await res.json()).fields?.fcmToken?.stringValue;
    if (t) return t;
  }
  return undefined;
}

export async function runNotifyDuels(env) {
  const sa = JSON.parse(env.FIREBASE_SERVICE_ACCOUNT);
  const project = sa.project_id;
  const auth = { authorization: `Bearer ${await accessToken(sa)}`, "content-type": "application/json" };
  const api = `https://firestore.googleapis.com/v1/projects/${project}/databases/(default)/documents`;

  const [waiting, played] = await Promise.all([
    owedDuels(api, auth, "AWAITING_OPPONENT", "pushedAt"),
    owedDuels(api, auth, "COMPLETE", "resultPushedAt"),
  ]);
  const planned = planDuelPushes(waiting, played, Date.now());
  const owed = withinBudget(planned);
  console.log(`unannounced duels: ${planned.length}, to push: ${planned.filter((p) => p.send).length}, this run: ${owed.length}`);

  for (const push of owed) {
    if (push.send) {
      const token = await tokenOf(api, auth, push.toUid);
      if (token) {
        const res = await fetch(`https://fcm.googleapis.com/v1/projects/${project}/messages:send`, {
          method: "POST", headers: auth,
          body: JSON.stringify({ message: {
            token, data: { type: push.type, duelId: push.duelId, fromNickname: push.fromNickname }, android: { priority: "HIGH" },
          } }),
        });
        console.log(`duel ${push.duelId} ${push.type} -> ${res.status}`);
        // an uninstalled app's token goes stale: expected over time, not a bug
        if (!res.ok) console.warn(await res.text());
      } else {
        console.log(`duel ${push.duelId}: no token for ${push.toUid}`);
      }
    }
    // Stamped either way: a missing or stale token is not worth retrying every five minutes.
    const patch = await fetch(`${api}/duels/${push.duelId}?updateMask.fieldPaths=${push.stamp}`, {
      method: "PATCH", headers: auth,
      body: JSON.stringify({ fields: { [push.stamp]: { integerValue: String(Date.now()) } } }),
    });
    if (!patch.ok) console.warn(`stamp ${push.duelId} ${patch.status}: ${await patch.text()}`);
  }
}

/** Runs one job, and leaves its result for the developer panel's "Arka plan işleri" tab. */
async function job(env, name, fn) {
  try { await fn(env); await recordRun(env, name, true); }
  catch (e) { console.error(`${name} failed`, e); await recordRun(env, name, false, e); }
}

export default {
  // Every five minutes the duel pushes, and two minutes later what the panel asked for (gifts, pushes, planned XP events):
  // two invocations, so each job has the 50 subrequests a free invocation allows to itself.
  async scheduled(event, env, ctx) {
    ctx.waitUntil(event.cron === ADMIN_CRON ? job(env, "process-admin-commands", runProcessAdminCommands) : job(env, "notify-duels", runNotifyDuels));
  },
  // Open the worker's URL to run it by hand and read the log; only answers with a secret in the query: ?key=<DUEL_PUSH_KEY>
  async fetch(request, env) {
    if (!env.DUEL_PUSH_KEY || new URL(request.url).searchParams.get("key") !== env.DUEL_PUSH_KEY) return new Response("ok");
    await job(env, "notify-duels", runNotifyDuels);
    await job(env, "process-admin-commands", runProcessAdminCommands);
    return new Response("ran");
  },
};
