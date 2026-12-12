// Shared pieces of the app's look: the popup window (AppWindowDialog.kt) and the orange action button (PrimaryButton).
import { S, getLang } from "./i18n.js";
export const el = (tag, cls, html) => { const e = document.createElement(tag); if (cls) e.className = cls; if (html != null) e.innerHTML = html; return e; };

/** The orange pill button of the app (PrimaryButton). */
export function primary(text, onClick, cls = "") { const b = el("button", "prim " + cls, `<span>${text}</span>`); if (onClick) b.onclick = onClick; return b; }

/**
 * The game's popup window: a centred parchment panel in a wooden frame with a title and a close button over a dimmed screen.
 * `body` and `footer` are elements; the body scrolls and the footer stays pinned. Returns the overlay (call .close() to remove).
 */
export function appWindow(host, { title, body, footer, centerTitle = false, onClose, cls = "" }) {
  const ov = el("div", "aw-ov " + cls), card = el("div", "aw-card"), inner = el("div", "aw-in");
  const head = el("div", "aw-head" + (centerTitle ? " ctr" : ""));
  const t = el("div", "aw-title", title); head.append(t);
  const close = () => { ov.remove(); onClose && onClose(); };
  if (!centerTitle) { const x = el("button", "aw-x", "✕"); x.setAttribute("aria-label", S("close")); x.onclick = close; head.append(x); }
  inner.append(head);
  const bd = el("div", "aw-body"); if (body) bd.append(body); inner.append(bd);
  if (footer) { const f = el("div", "aw-foot"); f.append(footer); inner.append(f); }
  card.append(inner); ov.append(card);
  ov.onclick = (e) => { if (e.target === ov) close(); };
  host.append(ov); ov.close = close;
  return ov;
}

/**
 * The invite messages the app shares (InviteShareUtil.kt), word for word: the one https link that opens the app when it is
 * installed and the download page when not (karalak.com/f/<code> for a friend, /d/<code> for a room), the code itself as the
 * fallback that always works, and the download page.
 */
const SITE = "https://karalak.com";
export function friendInviteText(code) {
  return [S("share_friend_invite"), S("share_friend_pitch"), "", S("share_friend_reward_hint"), "", S("share_invite_link", `${SITE}/f/${code}`), "",
    S("share_friend_code", code), S("share_friend_code_instructions"), "", S("share_room_not_installed", `${SITE}/indir`)].join("\n");
}
export function roomInviteText(code) {
  return [S("share_room_invite"), S("share_room_code", code), "", S("share_invite_link", `${SITE}/d/${code}`),
    S("share_room_installed", `karalak://join/${code}`), S("share_room_not_installed", `${SITE}/indir`)].join("\n");
}
/** The share sheet with [text]; where there is none, [code] is copied and [onCopied] runs. */
export async function shareInvite(text, code, onCopied) {
  try {
    if (navigator.share) { await navigator.share({ text }); return; }
    await navigator.clipboard.writeText(text); onCopied && onCopied();
  } catch (e) { if (e && e.name === "AbortError") return; try { await navigator.clipboard.writeText(code); onCopied && onCopied(); } catch {} }
}

/**
 * The pen picker's painted window (PaintedPenWindow.kt): one picture (880x1787: wooden sign with pencils on top, parchment,
 * vines), the title on the sign, a round close button on the top-right leaves and [body] on the parchment, scrolling there.
 * A tap outside closes it. Returns the overlay, with close().
 */
export function penWindow(host, { title, body, onClose }) {
  const ov = el("div", "pw-ov"), card = el("div", "pw-card");
  card.innerHTML = '<img src="img/pen_window.webp" alt="">';
  const close = () => { ov.remove(); onClose && onClose(); };
  const t = el("div", "pw-t", `<span class="fitw">${title}</span>`), x = el("button", "pw-x", "✕"), bd = el("div", "pw-body");
  x.setAttribute("aria-label", S("close")); x.onclick = close; bd.append(body);
  card.append(t, x, bd); ov.append(card);
  ov.onclick = (e) => { if (e.target === ov) close(); };
  host.append(ov); ov.close = close;
  return ov;
}

/**
 * The painted "leave?" window (PaintedExitDialog.kt): the stern crowned dog on exit_game_dialog (1100x795) or the sad one on
 * exit_dialog (1100x823, the menu's "Karalak'tan çık"). The picture carries the sign and both buttons; the words are laid over it.
 */
const EXIT = {
  game: { art: "exit_game_dialog", w: 1100, h: 795, title: [264, 353, 850, 440], msg: [285, 468, 821, 566], left: [149, 572, 545, 716], right: [557, 572, 949, 716], out: "#7a0e0e" },
  menu: { art: "exit_dialog", w: 1100, h: 823, title: [230, 357, 882, 447], msg: [300, 455, 812, 531], left: [163, 566, 543, 731], right: [560, 566, 940, 731], out: "#7a2a08" },
};
export function exitDialog(host, { style = "game", title, message, confirm, dismiss, onConfirm, onDismiss }) {
  const s = EXIT[style], pc = (v, t) => (v / t * 100).toFixed(3) + "%";
  const box = (r) => `left:${pc(r[0], s.w)};top:${pc(r[1], s.h)};width:${pc(r[2] - r[0], s.w)};height:${pc(r[3] - r[1], s.h)}`;
  const ov = el("div", "ex-ov"), card = el("div", "ex-card"); card.style.aspectRatio = `${s.w}/${s.h}`;
  card.innerHTML = `<img src="img/${s.art}.webp" alt="">`;
  const put = (cls, r, html) => { const e = el("div", cls, html); e.style.cssText = box(r); card.append(e); return e; };
  put("ex-t", s.title, `<span>${title}</span>`); put("ex-m", s.msg, `<span>${message}</span>`);
  const close = () => ov.remove();
  const left = put("ex-b l", s.left, `<span>${dismiss}</span>`), right = put("ex-b r", s.right, `<span style="-webkit-text-stroke-color:${s.out}">${confirm}</span>`);
  left.onclick = () => { close(); onDismiss && onDismiss(); }; right.onclick = () => { close(); onConfirm && onConfirm(); };
  ov.onclick = (e) => { if (e.target === ov) { close(); onDismiss && onDismiss(); } };
  ov.append(card); host.append(ov);
  // the painted window shows once its picture is ready (first open on a slow line), never as bare words on the dimmed screen
  const img = card.firstChild, show = () => ov.classList.remove("wait"); ov.classList.add("wait");
  if (img.complete && img.naturalWidth) show(); else { img.addEventListener("load", show, { once: true }); img.addEventListener("error", show, { once: true }); setTimeout(show, 1500); }
  // FitText: the title stays on one line (shrinking to half), the message may take three
  const fit = (e, base, lines, min) => { const sp = e.firstChild; let k = 1; sp.style.fontSize = base + "px"; while (k > min && (e.scrollHeight > e.clientHeight + 1 || sp.scrollWidth > e.clientWidth + 1 || (lines === 1 && sp.offsetHeight > base * 1.4))) { k -= 0.04; sp.style.fontSize = base * k + "px"; } };
  requestAnimationFrame(() => { const w = card.getBoundingClientRect().width, k = w / s.w; const t = card.querySelector(".ex-t"), m = card.querySelector(".ex-m"); t.style.whiteSpace = "nowrap"; fit(t, 80 * k, 1, 0.62); if (t.firstChild.scrollWidth > t.clientWidth + 1) { t.style.whiteSpace = "normal"; fit(t, 66 * k, 2, 0.4); } fit(m, 46 * k, 3, 0.5); card.querySelectorAll(".ex-b").forEach((b) => { const sp = b.firstChild, room = b.clientWidth - 2 * 40 * k; let q = 1; sp.style.fontSize = 68 * k + "px"; while (q > 0.4 && sp.scrollWidth > room) { q -= 0.03; sp.style.fontSize = 68 * k * q + "px"; } }); });
  return ov;
}

/**
 * The app's painted windows (the chest window, the "what is new" tour): one picture carries the sign, the parchment, the
 * plate and the button, and the words are laid over it at fixed spots of the picture. `w`/`h` are the picture's own size, so a
 * spot is given in its pixels; `--k` (card width / picture width) turns a font size in picture pixels into screen pixels.
 * Returns { ov, card, put, fit, close }; `below` is an optional element shown under the card (a second button).
 */
export function paintedCard(host, { art, w, h, cls = "", onClose, below }) {
  const pc = (v, t) => (v / t * 100).toFixed(3) + "%";
  const ov = el("div", "pc-ov wait " + cls), col = el("div", "pc-col"), card = el("div", "pc-card");
  card.style.setProperty("--ar", (w / h).toFixed(4)); card.style.aspectRatio = `${w}/${h}`;
  const img = el("img"); img.src = `img/${art}.webp`; img.alt = ""; card.append(img); col.append(card); if (below) col.append(below); ov.append(col);
  const close = () => { window.removeEventListener("resize", size); ov.remove(); onClose && onClose(); };
  const put = (c, r, html) => { const e = el("div", c, html); e.style.cssText = `left:${pc(r[0], w)};top:${pc(r[1], h)};width:${pc(r[2] - r[0], w)};height:${pc(r[3] - r[1], h)}`; card.append(e); return e; };
  const size = () => card.style.setProperty("--k", (card.getBoundingClientRect().width / w).toFixed(5));
  /** Shrinks the words in `e` (its first child) from `base` picture pixels until they fit its box on `lines` lines. */
  const fit = (e, base, lines = 1, min = 0.5) => { const sp = e.firstElementChild || e, k = card.getBoundingClientRect().width / w; let q = 1; sp.style.fontSize = base * k + "px"; while (q > min && (e.scrollHeight > e.clientHeight + 1 || sp.scrollWidth > e.clientWidth + 1 || (lines === 1 && sp.offsetHeight > base * k * 1.5))) { q -= 0.04; sp.style.fontSize = base * k * q + "px"; } };
  ov.onclick = (e) => { if (e.target === ov || e.target === col) close(); };
  host.append(ov); ov.close = close; window.addEventListener("resize", size);
  const show = () => { ov.classList.remove("wait"); size(); };
  if (img.complete && img.naturalWidth) show(); else { img.addEventListener("load", show, { once: true }); img.addEventListener("error", show, { once: true }); setTimeout(show, 1500); }
  size();
  return { ov, card, put, fit, close, size };
}

/**
 * The painted vine-and-parchment window with its button built in (PaintedFrameDialog.kt): a title and a body written on the parchment, the
 * body shrinking (down to half) to show whole, and `buttonText` on the painted orange button, which caves in under the finger. The picture
 * is 966 x 1595; a tap on the dimmed screen around it does what the button does.
 */
const FRAME = { art: "dialog_frame_btn", w: 966, h: 1595, title: [150, 205, 820, 305], body: [140, 315, 830, 1290], button: [178, 1378, 795, 1516] };
export function paintedFrameDialog(host, { title, body, buttonText, onClick }) {
  let fired = false; const fire = () => { if (!fired) { fired = true; onClick && onClick(); } };
  const card = paintedCard(host, { art: FRAME.art, w: FRAME.w, h: FRAME.h, cls: "pf", onClose: fire });
  card.card.setAttribute("role", "dialog"); card.card.setAttribute("aria-label", title);
  const t = card.put("pc-t", FRAME.title, "<span></span>"); t.firstChild.textContent = title;
  const b = card.put("pf-body", FRAME.body, "<span></span>");
  String(body).split("\n").forEach((line, i) => { if (i) b.firstChild.append(document.createElement("br")); b.firstChild.append(document.createTextNode(line)); });
  const btn = card.put("pc-btn", FRAME.button, '<span class="pc-lt"></span>'); btn.firstChild.textContent = buttonText; btn.onclick = () => card.close();
  card.fit(t, 66, 1, 0.6); card.fit(b, 42, 99, 0.5); card.fit(btn, 60, 1, 0.5);
  return card;
}

/**
 * "How do you want to play?" over a friend (PlayChoiceDialog.kt): a live room right now, or a duel the friend answers whenever they like. The
 * window is one painted picture (948 x 1152) carrying the ribbon, the two orange bars with their icons and the two cream boxes under them;
 * the words are laid over it, and a tap on a whole orange bar chooses it.
 */
export function playChoiceDialog(host, { onRoom, onDuel }) {
  const card = paintedCard(host, { art: "play_choice_window", w: 948, h: 1152, cls: "pcw" }), { put, fit } = card;
  card.card.setAttribute("role", "dialog"); card.card.setAttribute("aria-label", S("friends_pick_title"));
  const lettered = (r, text, outline, base, min, title) => { const e = put("pc-lbl", r, '<span class="pc-lt"></span>'); e.style.setProperty("--ol", outline); e.firstChild.textContent = text; fit(e, base, 1, min); return e; };
  lettered([225, 140, 735, 245], S("friends_pick_title"), "#3a0f5e", 84, 0.45, true);
  const choice = (label, desc, barTop, descTop, fn) => {
    const bar = put("pc-btn", [95, barTop, 850, barTop + 144], ""); bar.setAttribute("role", "button"); bar.setAttribute("aria-label", label);
    bar.onclick = () => { card.close(); fn(); };
    lettered([95 + 228, barTop + 14, 95 + 228 + 515, barTop + 14 + 112], label, "#8a3a00", 64, 0.5);
    const d = put("pc-desc", [125, descTop, 820, descTop + 96], "<span></span>"); d.firstChild.textContent = desc; fit(d, 33, 3, 0.5);
  };
  choice(S("friends_pick_room"), S("friends_pick_room_desc"), 406, 560, onRoom);
  choice(S("friends_pick_duel"), S("friends_pick_duel_desc"), 708, 862, onDuel);
  return card;
}

/**
 * Ads only exist in the phone app, so every "watch an ad" spot on the web says so and sends the player to the store instead
 * of pretending to show one.
 */
// ReportPlayerDialog: four fixed reasons in the game's painted window (as in the app), then a thank-you. [context] says where it came from.
export function reportPlayerDialog(net, uid, nickname, context) {
  const body = el("div", "rp-win"), foot = el("div", "ao-foot"), cancel = el("button", "pill orange small"), span = document.createElement("span"); // orange: apart from the cream reasons
  cancel.append(span); foot.append(cancel);
  const ov = appWindow(document.getElementById("stage"), { title: S("report_player_title"), body, footer: foot });
  cancel.onclick = () => ov.close();
  const show = (text, chips) => { body.replaceChildren(el("p", "rp-sub", text), ...(chips.length ? [el("div", "rp-reasons")] : [])); if (chips.length) body.lastChild.append(...chips); span.textContent = S(chips.length ? "report_drawing_cancel" : "close"); };
  const reasons = [["NAME", "report_player_reason_name"], ["BEHAVIOUR", "report_player_reason_behaviour"], ["CHEATING", "report_player_reason_cheating"], ["OTHER", "report_player_reason_other"]];
  const chips = reasons.map(([reason, key]) => {
    const b = el("button", "pill cream small"); b.append(Object.assign(document.createElement("span"), { textContent: S(key) }));
    b.onclick = async () => {
      show("…", []);
      try { await net.reportPlayer(uid, nickname, reason, context); show(S("report_drawing_sent"), []); }
      catch { show(S("report_drawing_failed"), []); }
    };
    return b;
  });
  show(S("report_player_subtitle", nickname), chips);
}

export const PLAY_URL = "https://play.google.com/store/apps/details?id=com.sualtikasifi.cizimhafiza";
const APP_ONLY = {
  tr: { title: "Uygulamada", body: "Reklam ödülleri yalnızca Karalak uygulamasında. Google Play'den indirip bu ödülü orada alabilirsin!", go: "Uygulamayı Aç", close: "Kapat" },
  en: { title: "In the app", body: "Ad rewards are only in the Karalak app. Get it on Google Play to claim this reward there!", go: "Get the app", close: "Close" },
  pt: { title: "No app", body: "As recompensas de anúncio ficam só no app do Karalak. Baixe na Google Play para resgatar esta recompensa lá!", go: "Baixar o app", close: "Fechar" },
  es: { title: "En la app", body: "Las recompensas por anuncios solo están en la app de Karalak. ¡Descárgala en Google Play para reclamar esta recompensa ahí!", go: "Descargar la app", close: "Cerrar" },
};
export function appOnlyDialog(host) {
  const x = APP_ONLY[getLang()] || APP_ONLY.en;
  const body = el("div", "ao-body", `<div class="ao-ic">📱</div><p>${x.body}</p>`);
  const foot = el("div", "ao-foot"), go = primary(x.go, () => { window.open(PLAY_URL, "_blank", "noopener"); ov.close(); });
  foot.append(go);
  const ov = appWindow(host, { title: x.title, body, footer: foot, centerTitle: false });
  return ov;
}

/** The spark of the "+10 Saniye" joker, as in the app's DrawingScreen: a glowing head with a trail curves from [from] to [to], then bursts and a "+10" rises. */
export function sparkFlight(from, to, label) {
  const a = from.getBoundingClientRect(), b = to.getBoundingClientRect();
  const A = { x: a.left + a.width / 2, y: a.top + a.height / 2 }, B = { x: b.left + b.width / 2, y: b.top + b.height / 2 };
  const C = { x: (A.x + B.x) / 2 - innerWidth * 0.12, y: Math.min(A.y, B.y) - innerHeight * 0.05 };
  const at = (t) => { const u = 1 - t; return { x: u * u * A.x + 2 * u * t * C.x + t * t * B.x, y: u * u * A.y + 2 * u * t * C.y + t * t * B.y }; };
  const root = document.createElement("div"); root.className = "spark-root"; document.body.appendChild(root);
  const dot = (cls) => { const d = document.createElement("i"); d.className = cls; root.appendChild(d); return d; };
  const head = dot("spark-head"), trail = Array.from({ length: 12 }, () => dot("spark-trail"));
  const burst = Array.from({ length: 10 }, () => dot("spark-bit")), glow = dot("spark-glow"), plus = document.createElement("b");
  plus.className = "spark-plus"; plus.textContent = label; root.appendChild(plus);
  const put = (e, p, sc = 1, al = 1) => { e.style.transform = `translate(${p.x}px,${p.y}px) translate(-50%,-50%) scale(${sc})`; e.style.opacity = al; };
  const FLY = 650, BURST = 600, t0 = performance.now();
  const step = (now) => {
    const t = now - t0;
    if (t < FLY) {
      const f = t / FLY; put(head, at(f));
      trail.forEach((e, k) => { const g = 1 - k / 12; put(e, at(Math.max(0, f - k * 0.025)), g, 0.55 * g); });
      [...burst, glow, plus].forEach((e) => (e.style.opacity = 0));
    } else if (t < FLY + BURST) {
      const l = (t - FLY) / BURST, fade = 1 - l;
      head.style.opacity = 0; trail.forEach((e) => (e.style.opacity = 0));
      put(glow, B, 0.3 + l, 0.9 * fade);
      burst.forEach((e, i) => { const ang = i * Math.PI * 2 / 10; put(e, { x: B.x + Math.cos(ang) * 60 * l, y: B.y + Math.sin(ang) * 60 * l }, fade, fade); });
      put(plus, { x: B.x, y: B.y + 44 + 30 * l }, 1, fade);
    } else return root.remove();
    requestAnimationFrame(step);
  };
  requestAnimationFrame(step);
}

/**
 * "Your streak is about to break" (PaintedStreakRescueDialog.kt): the crowned dog over a wooden board with the title banner and the broken
 * flame (streak_rescue_card, 1032 x 1454). The title arches on the banner, the line sits under the flame, and the two pill buttons are drawn
 * in code with a lip under their face, so they cave in under the finger. A tap beside the card dismisses, like the app's dialog.
 */
const RESCUE_CARD = { w: 1032, h: 1454, title: [215, 312, 815, 456], msg: [190, 712, 842, 892], act: [115, 948, 917, 1112], dis: [175, 1150, 857, 1266] };
export function streakRescueDialog(host, { title, message, rescueText, dismissText, onRescue, onDismiss }) {
  const R = RESCUE_CARD;
  let done = false; const dismiss = () => { if (!done) { done = true; onDismiss && onDismiss(); } };
  const card = paintedCard(host, { art: "streak_rescue_card", w: R.w, h: R.h, cls: "srx", onClose: dismiss });
  card.card.setAttribute("role", "dialog"); card.card.setAttribute("aria-label", title);
  // the title on an arch (fixedBend 56: the middle rises 0.56 of the letter size), shrunk to the banner's width down to half its size;
  // a title still too long then goes on two arched lines (maxLines 2), as in the app
  const tw = R.title[2] - R.title[0], th = R.title[3] - R.title[1], ns = "http://www.w3.org/2000/svg", svg = document.createElementNS(ns, "svg");
  svg.setAttribute("viewBox", `0 0 ${tw} ${th}`); svg.setAttribute("aria-hidden", "true");
  const words = String(title).split(" "), split = (() => { let best = null; for (let i = 1; i < words.length; i++) { const l1 = words.slice(0, i).join(" "), l2 = words.slice(i).join(" "), d = Math.abs(l1.length - l2.length); if (!best || d < best.d) best = { d, lines: [l1, l2] }; } return best ? best.lines : [title]; })();
  const draw = (lines, fs) => {
    const sag = 0.56 * fs * (lines.length > 1 ? 0.6 : 1), lh = fs * 1.02, top = th / 2 - (lines.length - 1) * lh / 2;
    svg.innerHTML = lines.map((_, i) => { const base = top + i * lh + fs * 0.34 + sag / 2; return `<path id="srx-arc${i}" fill="none" d="M -60 ${base + sag * 0.5} Q ${tw / 2} ${base - 2 * sag} ${tw + 60} ${base + sag * 0.5}"/>`; }).join("")
      + lines.map((_, i) => `<text text-anchor="middle" font-size="${fs}"><textPath href="#srx-arc${i}" startOffset="50%"></textPath></text>`).join("");
    svg.querySelectorAll("textPath").forEach((t, i) => (t.textContent = lines[i]));
    let len = 0; svg.querySelectorAll("text").forEach((t) => { try { len = Math.max(len, t.getComputedTextLength()); } catch {} }); return len;
  };
  const fitTitle = () => {
    const room = tw - 24, len = draw([title], 98);
    if (len <= room) return; if (98 * room / len >= 49) { draw([title], 98 * room / len); return; }
    const l2 = draw(split, 70); draw(split, Math.max(40, Math.min(70, 70 * room / Math.max(1, l2))));
  };
  card.put("srx-t", R.title, "").append(svg); fitTitle();
  if (document.fonts && document.fonts.ready) document.fonts.ready.then(fitTitle);
  const msg = card.put("srx-m", R.msg, "<span></span>"); msg.firstChild.textContent = message;
  const button = (r, cls, html, fn) => { const b = card.put("srx-b " + cls, r, `<i class="lip"></i><b class="face">${html}</b>`); b.setAttribute("role", "button"); b.onclick = (e) => { e.stopPropagation(); fn(); }; return b; };
  const play = '<svg class="srx-play" viewBox="0 0 24 24"><circle cx="12" cy="12.5" r="12" fill="#0003"/><circle cx="12" cy="12" r="12" fill="#fff"/><path d="M9.8 7 17.5 12 9.8 17z" fill="#f07a05" stroke="#f07a05" stroke-width="1.7" stroke-linejoin="round"/></svg>';
  const act = button(R.act, "go", `${play}<span></span>`, () => onRescue && onRescue()); act.querySelector("span").textContent = rescueText;
  const dis = button(R.dis, "no", "<span></span>", () => card.close()); dis.querySelector("span").textContent = dismissText;
  const fitAll = () => { fitTitle(); card.fit(msg, 47, 3, 0.5); card.fit(act.querySelector(".face"), 62, 1, 0.5); card.fit(dis.querySelector(".face"), 54, 1, 0.55); };
  fitAll(); requestAnimationFrame(fitAll);
  return card;
}
