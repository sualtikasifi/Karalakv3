// The running XP event on the home screen, as in the app: a painted sign (+%30, +%50, 2x or 3x) on the Hızlı Eşleş card, and a banner along
// the top that shows for 5 seconds on every return to the home screen (it fades in, holds still, fades out; it does not blink).
import * as net from "./firebase.js";
import { S, loadStrings } from "./i18n.js";

const SHOW_MS = 5000;
let tick = null;
const two = (n) => String(n).padStart(2, "0");
const countdown = (ms) => { const s = Math.max(0, Math.floor(ms / 1000)), h = Math.floor(s / 3600), m = Math.floor((s % 3600) / 60); return h > 0 ? `${h}:${two(m)}:${two(s % 60)}` : `${m}:${two(s % 60)}`; };
/** "2x" for a double, "%30" for a 1.3 (the same label the app writes). */
export const multiplierLabel = (m) => (m >= 2 - 1e-6 ? Math.round(m) + "x" : "%" + Math.round((m - 1) * 100));

/** The event's name set along the ribbon's arch (an SVG text on a path, shrunk to fit long names), like the app's curved lettering. */
function ribbonText(box, text) {
  const NS = "http://www.w3.org/2000/svg", size = Math.max(28, Math.min(58, 500 / Math.max(1, text.length * 0.58)));
  box.textContent = "";
  const svg = document.createElementNS(NS, "svg"); svg.setAttribute("viewBox", "0 0 580 130");
  const path = document.createElementNS(NS, "path"); path.setAttribute("id", "xb-arc"); path.setAttribute("d", "M10 92 Q290 28 570 92"); path.setAttribute("fill", "none");
  const t = document.createElementNS(NS, "text"), tp = document.createElementNS(NS, "textPath");
  tp.setAttribute("href", "#xb-arc"); tp.setAttribute("startOffset", "50%"); tp.setAttribute("text-anchor", "middle"); tp.textContent = text;
  t.setAttribute("font-size", size); t.append(tp); svg.append(path, t); box.append(svg);
}

export async function paintXpEvent(c) {
  const { $ } = c, sign = $("h-xpsign"), badge = $("h-xpbadge"), banner = $("h-xpbanner"); if (!sign || !banner) return;
  const hide = () => { sign.classList.add("hidden"); badge.classList.add("hidden"); banner.classList.add("hidden"); clearInterval(tick); tick = null; };
  let ev; try { [ev] = await Promise.all([net.xpEventInfo(), loadStrings().catch(() => {})]); } catch { return hide(); }
  if (!ev || ev.mult <= 1 || Date.now() >= ev.endsAt) return hide();
  const dbl = Math.abs(ev.mult - 2) < 1e-6;
  // the sign of the nearest multiplier (the same choice as the app's boostSignRes); the two percent signs are wider
  const kind = ev.mult < 1.4 ? "30" : ev.mult < 1.75 ? "50" : ev.mult < 2.5 ? "2x" : "3x", wide = ev.mult < 1.75;
  sign.src = `img/xp_badge_${kind}.webp`;
  sign.classList.remove("hidden"); badge.classList.add("hidden");
  // placed in art units through the stage's --u (like the app's box(...)): the card's top edge, centred on it
  const at = wide ? [371, 745, 104, 84] : [381, 750, 84, 74];
  ["left", "top", "width", "height"].forEach((k, i) => { sign.style[k] = `calc(var(--u) * ${at[i]})`; });
  {
    banner.classList.remove("hidden");
    ribbonText(banner.querySelector(".xb-name"), ev.label || S("xp_event_default_name"));
    banner.querySelector(".xb-sub").textContent = S(dbl ? "xp_event_banner_sub" : "xp_event_banner_sub_percent", multiplierLabel(ev.mult));
    banner.style.animation = "none"; void banner.offsetWidth;
    banner.style.animation = `xpb ${SHOW_MS}ms linear forwards`;
    banner.onanimationend = () => banner.classList.add("hidden");
  }
  clearInterval(tick);
  const upd = () => { const left = ev.endsAt - Date.now(); if (left <= 0) return hide(); banner.querySelector(".xb-time").textContent = countdown(left); };
  upd(); tick = setInterval(upd, 1000);
}
