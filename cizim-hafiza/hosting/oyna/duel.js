// Asynchronous friend duels (DuelListScreen.kt / CreateDuelScreen.kt): the challenger plays a normal round that becomes a
// challenge; the friend plays the same words later. Documents are the same duels/{id} the Android app reads.
import * as net from "./firebase.js";
import { S } from "./i18n.js";
import { el, appWindow, primary, appOnlyDialog } from "./ui.js";

const HIST = "duelHistory";
export const history = () => { try { return JSON.parse(localStorage.getItem(HIST) || "[]"); } catch { return []; } };
const saveHist = (l) => { try { localStorage.setItem(HIST, JSON.stringify(l.slice(0, 60))); } catch {} };
/** Copies finished duels a snapshot carries into the on-phone history (DuelHistoryStore.archive). */
function archive(list, uid) {
  const h = history(), ids = new Set(h.map((e) => e.id)); let ch = false;
  for (const d of list) {
    if (d.status !== "COMPLETE" || d.opponentScore == null) continue;
    const mine = d.challengerUid === uid, oc = d.opponentCorrectCount ?? 0;
    const e = { id: d.id, iAmChallenger: mine, otherName: mine ? d.opponentName : d.challengerName, myScore: mine ? d.challengerScore : d.opponentScore, otherScore: mine ? d.opponentScore : d.challengerScore, myCorrect: mine ? d.challengerCorrectCount : oc, otherCorrect: mine ? oc : d.challengerCorrectCount, totalWords: d.items.length, finishedAt: d.completedAt || d.createdAt, seen: mine ? d.seenByChallenger : true };
    if (!ids.has(d.id)) { h.push(e); ch = true; }
    else { const o = h.find((x) => x.id === d.id); if (o.iAmChallenger && !o.seen && e.seen) { o.seen = true; ch = true; } }
  }
  if (ch) saveHist(h.sort((a, b) => b.finishedAt - a.finishedAt));
}
export function recordReceived(duel, myScore, myCorrect) {
  const h = history().filter((e) => e.id !== duel.id);
  h.unshift({ id: duel.id, iAmChallenger: false, otherName: duel.challengerName, myScore, otherScore: duel.challengerScore, myCorrect, otherCorrect: duel.challengerCorrectCount, totalWords: duel.items.length, finishedAt: Date.now(), seen: true });
  saveHist(h);
}

let unsub = null, state = { incoming: [], sent: [], received: [], loading: true }, reqs = [], unReq = null, myUid = "";

export async function openDuels(c) {
  stopDuels(); state = { incoming: [], sent: [], received: [], loading: true }; reqs = []; renderDuels(c);
  try {
    myUid = await net.myUid();
    unsub = await net.listenDuels((s) => { state = { ...s, loading: false }; archive([...s.sent, ...s.received], myUid); renderDuels(c); });
    unReq = await net.listen("friendRequests", (l) => { reqs = l; renderDuels(c); });
  } catch { state.loading = false; renderDuels(c); }
}
export function stopDuels() { try { if (unsub) unsub(); if (unReq) unReq(); } catch {} unsub = unReq = null; }

const empty = (icon, text) => `<div class="du-empty"><img src="img/${icon}.webp" alt=""><span>${text}</span></div>`;
const card = (kind, title, rows) => {
  const d = el("div", "du-card " + kind), b = el("div", "du-cb");
  rows.forEach((r) => b.append(r));
  d.append(el("i", "du-bgp"), el("div", "du-ct", title), b); return d;
};
const esc = (s) => String(s).replace(/[&<>"]/g, (ch) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;" }[ch]));
const pill = (cls, text, fn) => { const b = el("button", "du-pill " + cls, `<span>${text}</span>`); b.onclick = fn; return b; };
const holder = (html) => el("div", "", html);

export function renderDuels(c) {
  if (c.current() !== "duels") return;
  const root = c.$("du-scroll"); root.replaceChildren();
  const hist = history().sort((a, b) => b.finishedAt - a.finishedAt).slice(0, 20), pending = state.sent.filter((d) => d.status === "AWAITING_OPPONENT");
  // incoming: challenges to play + friend requests to answer
  const inc = [];
  if (state.loading) inc.push(holder("<div class='du-empty'>…</div>"));
  else if (!state.incoming.length && !reqs.length) inc.push(holder(empty("du_ic_mail", S("duel_list_requests_empty"))));
  else {
    state.incoming.forEach((d) => {
      const r = el("div", "du-row", `<img src="img/du_av_other.webp" alt=""><div class="du-nm"><b>${esc(d.challengerName)}</b><small>${S("duel_list_word_count", d.items.length)}</small></div>`);
      r.append(pill("o w", S("duel_list_incoming_play"), () => c.playDuel(d)));
      // turning the challenge down removes it for both players, so it is asked first
      const x = el("img", "x", ""); x.src = "img/du_x.webp"; x.alt = S("duel_list_decline_cd");
      x.onclick = () => c.confirm(S("duel_list_decline_message", d.challengerName), S("duel_list_decline_confirm"), () => { net.deleteDuel(d.id).catch(() => {}); }, { title: S("duel_list_decline_title"), no: S("duel_list_decline_cancel"), danger: true });
      r.append(x); inc.push(r);
    });
    reqs.forEach((q) => {
      const r = el("div", "du-req", `<div class="du-row"><img src="img/du_av_other.webp" alt=""><div class="du-nm"><b>${S("duel_list_friend_request", esc(q.fromNickname || "?"))}</b></div></div>`), b = el("div", "du-two");
      b.append(pill("b", S("friends_request_decline"), () => net.declineRequest(q.id)), pill("g", S("friends_request_accept"), () => net.acceptRequest(q, c.P.nick)));
      r.append(b); inc.push(r);
    });
  }
  root.append(card("a", S("duel_list_requests_title"), inc));
  // recent: finished duels, both directions
  const rec = [];
  if (!state.loading && !hist.length) rec.push(holder(empty("du_ic_out", S("duel_list_recent_empty"))));
  else hist.forEach((h) => {
    const w = h.myScore > h.otherScore ? true : h.myScore < h.otherScore ? false : null, isNew = h.iAmChallenger && !h.seen;
    const key = w === true ? "duel_list_status_won" : w === false ? "duel_list_status_lost" : "duel_list_status_tied";
    const sc = (name, s, cor, hi) => `<div class="du-sc"><span>${esc(name)}</span><b${hi ? ' class="win"' : ""}>${s}</b><small>${S("online_correct_of_total", cor, h.totalWords)}</small></div>`;
    const r = el("div", "du-rec", `<div class="du-vh"><b class="${w === true ? "win" : w === false ? "loss" : ""}">${S(key)}</b>${isNew ? '<i class="dot"></i>' : ""}<img class="x" src="img/du_x.webp" alt="${S("duel_list_delete")}"></div><div class="du-vr"><img src="img/du_av_me.webp" alt="">${sc(S("quick_match_you"), h.myScore, h.myCorrect, w === true)}<img src="img/du_vs.webp" alt="">${sc(h.otherName, h.otherScore, h.otherCorrect, w === false)}<img src="img/du_av_other.webp" alt=""></div>`);
    r.querySelector(".x").onclick = (e) => { e.stopPropagation(); saveHist(history().filter((x) => x.id !== h.id)); net.deleteDuel(h.id).catch(() => {}); renderDuels(c); };
    r.onclick = () => {
      if (isNew) { saveHist(history().map((x) => (x.id === h.id ? { ...x, seen: true } : x))); net.markDuelSeen(h.id).catch(() => {}); renderDuels(c); }
      const b = el("div", "du-dlg", `<p>${S("duel_result_score_format", S("quick_match_you"), h.myScore)}</p><p>${S("duel_result_score_format", esc(h.otherName), h.otherScore)}</p>`);
      const ov = appWindow(c.$("duels"), { title: S(key), body: b, centerTitle: true, footer: primary(S("close"), () => ov.close()) });
    };
    rec.push(r);
  });
  root.append(card("b", S("duel_list_recent_title"), rec));
  // sent and still waiting
  const snt = [];
  if (!state.loading && !pending.length) snt.push(holder(empty("du_ic_out", S("duel_list_sent_empty"))));
  else pending.forEach((d) => {
    const r = el("div", "du-row", `<img src="img/du_av_other.webp" alt=""><div class="du-nm"><b>${esc(d.opponentName)}</b><small>${S("duel_list_status_waiting")}</small></div><img class="x" src="img/du_x.webp" alt="${S("duel_list_delete")}">`);
    r.querySelector(".x").onclick = () => net.deleteDuel(d.id).catch(() => {}); snt.push(r);
  });
  root.append(card("c", S("duel_list_sent_title"), snt));
}

/**
 * CreateDuelScreen: how many words, then the normal round starts. One painted scene (img/duel_create_bg: the arena, the sign, two
 * paper cards and a button, all left empty) with the texts and the count choice laid over it in the picture's own 841 x 1870 units,
 * exactly as CreateDuelScreen.kt does.
 */
export function openCreateDuel(c, opp) {
  const COUNTS = [10, 20, 30, 40, 50]; let count = 10;
  const host = c.$("stage"), ov = el("div", "dc-scene"), board = el("div", "dc-board");
  ov.append(board); host.append(ov);
  const at = (x, y, w, h) => `left:calc(var(--k)*${x});top:calc(var(--k)*${y});width:calc(var(--k)*${w});height:calc(var(--k)*${h})`;
  const txt = (cls, x, y, w, h, fs, html) => `<div class="dc-t ${cls}" data-fs="${fs}" style="${at(x, y, w, h)}"><span>${html}</span></div>`;
  const close = () => { removeEventListener("resize", fit); ov.remove(); };
  const paint = () => {
    // The back button is not painted in the scene any more: join_back, 16 dp in, 12 dp under the top, 56 dp square (as on the friends page).
    // The two duel buttons are pictures of their own (duel_btn_classic / duel_btn_gold) with their words beside the picture.
    const artBtn = (cls, img, x, y, w, h, lx, lw, label) => `<button class="dc-art ${cls}" style="${at(x, y, w, h)}"><img src="img/${img}.webp" alt=""><span class="dc-t lt ${cls}" data-fs="41" style="left:calc(var(--k)*${lx - x});top:calc(var(--k)*-4);width:calc(var(--k)*${lw});height:calc(var(--k)*${h})"><span>${label}</span></span></button>`;
    board.innerHTML = `<img class="dc-bg" src="img/duel_create_bg.webp" alt="">
      ${txt("lt", 128, 352, 372, 96, 66, S("duel_create_title"))}
      ${txt("lt pu", 190, 590, 462, 76, 50, S("duel_create_opponent", esc(opp.name)))}
      ${txt("body", 78, 694, 685, 246, 30, S("duel_create_explainer", esc(opp.name)))}
      ${txt("body", 236, 974, 522, 94, 29, S("duel_create_streak_hint"))}
      ${txt("lt pu", 168, 1186, 506, 68, 38, S("select_word_count"))}
      <div class="dc-counts" style="${at(50, 1290, 741, 108)}">${COUNTS.map((n) => `<button class="${n === count ? "on" : ""}" data-n="${n}" data-fs="56"><span>${n}</span>${n === count ? "<i>✓</i>" : ""}</button>`).join("")}</div>
      ${artBtn("gr", "duel_btn_classic", 19, 1461, 404, 171, 190, 192, S("duel_classic"))}
      ${artBtn("go", "duel_btn_gold", 416, 1462, 408, 173, 596, 192, S("stake_picker_title"))}`;
    const back = el("button", "dc-back"); back.setAttribute("aria-label", S("close")); back.innerHTML = '<img src="img/join_back.webp" alt="">'; board.append(back);
    back.onclick = close;
    board.querySelector(".dc-art.gr").onclick = () => { close(); c.startDuelChallenge(opp, count); };
    // the gold duel (a stake of gold) is played in the app only
    board.querySelector(".dc-art.go").onclick = () => appOnlyDialog(c.$("stage"));
    board.querySelectorAll("[data-n]").forEach((b) => (b.onclick = () => { count = +b.dataset.n; paint(); }));
    fit();
  };
  // The scene covers the screen like a background-size:cover picture, top-aligned (the same rule as the app's Crop + TopCenter).
  const fit = () => {
    const R = ov.getBoundingClientRect(), k = Math.max(R.width / 841, R.height / 1870);
    board.style.setProperty("--k", k + "px"); board.style.width = 841 * k + "px"; board.style.height = 1870 * k + "px"; board.style.left = (R.width - 841 * k) / 2 + "px";
    // a text that does not fit its box (a long name, another language) shrinks until it does
    board.querySelectorAll("[data-fs]").forEach((e) => {
      const t = e.querySelector("span") || e; let f = +e.dataset.fs * k; const min = f * 0.55; e.style.fontSize = f + "px";
      while ((t.scrollHeight > e.clientHeight + 1 || t.scrollWidth > e.clientWidth + 1) && f > min) { f *= 0.94; e.style.fontSize = f + "px"; }
      if (t.scrollWidth > e.clientWidth + 1 && e.classList.contains("lt")) e.classList.add("clip"); // still too long at the smallest size: cut with an ellipsis
    });
  };
  addEventListener("resize", fit); paint(); document.fonts && document.fonts.ready.then(fit);
}
