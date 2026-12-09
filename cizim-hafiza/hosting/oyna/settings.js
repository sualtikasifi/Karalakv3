import * as net from "./firebase.js";
import { S, useAppTexts, getLang } from "./i18n.js";
import * as eco from "./economy.js";
import { openNow } from "./chests.js";
import { paintedCard, appWindow, primary } from "./ui.js";

const L = {
  tr: { title: "Ayarlar", sound: "Ses ve Titreşim", rows: ["Tüm Sesler", "Müzik", "Titreşim", "Bildirimler"], code: "Kupon kodu", use: "Kullan", how: "Kodlar nasıl kazanılır?",
        lang: "Dil", tut: "Eğitimi Tekrar İzle", bug: "Sorun Bildir", acc: "Hesap", rate: "Uygulamayı Puanla", priv: "Gizlilik Politikası", ver: "Web sürümü",
        won: (g, x, c) => [g && `+${g} altın`, x && `+${x} XP`, c && `Kasalar uygulamada geçerli`].filter(Boolean).join(" · ") || "Kod kabul edildi",
        err: { notfound: "Kod bulunamadı. Kontrol edip tekrar dene.", expired: "Bu kodun süresi dolmuş.", exhausted: "Bu kodun hakkı bitmiş.", used: "Bu kodu zaten kullandın.", network: "Sunucuya ulaşılamadı. Bağlantını kontrol et." },
        howBody: "Kupon kodlarını @karalakapp sosyal medya hesaplarımızdan paylaşıyoruz. Kaçırmamak için bizi Instagram ve TikTok'ta takip et!", close: "Kapat", soon: "Çok yakında", tutMsg: "Eğitim uygulamada var." },
  en: { title: "Settings", sound: "Sound & Vibration", rows: ["All Sounds", "Music", "Vibration", "Notifications"], code: "Coupon code", use: "Redeem", how: "How to get codes",
        lang: "Language", tut: "Replay Tutorial", bug: "Report a Bug", acc: "Account", rate: "Rate the App", priv: "Privacy Policy", ver: "Web version",
        won: (g, x, c) => [g && `+${g} gold`, x && `+${x} XP`, c && `Chests apply in the app`].filter(Boolean).join(" · ") || "Code accepted",
        err: { notfound: "Code not found. Check it and try again.", expired: "This code has expired.", exhausted: "This code has been used up.", used: "You have already used this code.", network: "Could not reach the server. Check your connection." },
        howBody: "We share coupon codes on our @karalakapp social accounts. Follow us on Instagram and TikTok so you don't miss one!", close: "Close", soon: "Coming soon", tutMsg: "The tutorial lives in the app." },
  pt: { title: "Ajustes", sound: "Som e Vibração", rows: ["Todos os Sons", "Música", "Vibração", "Notificações"], code: "Código de cupom", use: "Resgatar", how: "Como conseguir códigos",
        lang: "Idioma", tut: "Repetir Tutorial", bug: "Relatar um Problema", acc: "Conta", rate: "Avaliar o App", priv: "Política de Privacidade", ver: "Versão web",
        won: (g, x, c) => [g && `+${g} de ouro`, x && `+${x} XP`, c && `Os baús valem no app`].filter(Boolean).join(" · ") || "Código aceito",
        err: { notfound: "Código não encontrado. Confira e tente de novo.", expired: "Este código expirou.", exhausted: "Este código já se esgotou.", used: "Você já usou este código.", network: "Não foi possível falar com o servidor. Verifique sua conexão." },
        howBody: "Compartilhamos códigos de cupom nas nossas redes @karalakapp. Siga a gente no Instagram e no TikTok para não perder nenhum!", close: "Fechar", soon: "Em breve", tutMsg: "O tutorial fica no app." },
  es: { title: "Ajustes", sound: "Sonido y Vibración", rows: ["Todos los Sonidos", "Música", "Vibración", "Notificaciones"], code: "Código de cupón", use: "Canjear", how: "Cómo conseguir códigos",
        lang: "Idioma", tut: "Repetir Tutorial", bug: "Reportar un Problema", acc: "Cuenta", rate: "Calificar la App", priv: "Política de Privacidad", ver: "Versión web",
        won: (g, x, c) => [g && `+${g} de oro`, x && `+${x} XP`, c && `Los cofres valen en la app`].filter(Boolean).join(" · ") || "Código aceptado",
        err: { notfound: "Código no encontrado. Revísalo e inténtalo de nuevo.", expired: "Este código expiró.", exhausted: "Este código ya se agotó.", used: "Ya usaste este código.", network: "No se pudo conectar con el servidor. Revisa tu conexión." },
        howBody: "Compartimos códigos de cupón en nuestras redes @karalakapp. ¡Síguenos en Instagram y TikTok para no perderte ninguno!", close: "Cerrar", soon: "Próximamente", tutMsg: "El tutorial está en la app." },
};
const PRIV = "/gizlilik"; // the privacy policy (hosting/gizlilik), which links on to the terms of use
const RATE = "https://play.google.com/store/apps/details?id=com.sualtikasifi.cizimhafiza";

/** Supported languages: add a line here (and its strings) when a new one ships, as in SupportedLanguage.kt. */
export const LANGS = [{ code: "en", label: "English", flag: "🇺🇸" }, { code: "tr", label: "Türkçe", flag: "🇹🇷" }, { code: "pt", label: "Português (Brasil)", flag: "🇧🇷" }, { code: "es", label: "Español", flag: "🇪🇸" }];
/** The app's language menu: a small list that drops under the row, the current language first, the rest in alphabetical order of their own names. */
function openLangMenu(c) {
  const row = c.$("se-lang"), cur = c.lang(), stage = c.$("stage");
  document.getElementById("lang-menu")?.remove();
  const veil = document.createElement("div"); veil.id = "lang-menu";
  const box = document.createElement("div"); box.className = "lm-box";
  [...LANGS].sort((a, b) => (b.code === cur) - (a.code === cur) || a.label.localeCompare(b.label)).forEach((l) => {
    const b = document.createElement("button"); b.className = "lm-item" + (l.code === cur ? " on" : ""); b.innerHTML = `<span>${l.flag}</span><span>${l.label}</span>`;
    b.onclick = () => { veil.remove(); if (l.code !== cur) c.setLang(l.code); }; box.append(b);
  });
  veil.append(box); veil.onclick = (e) => { if (e.target === veil) veil.remove(); }; stage.append(veil);
  const r = row.getBoundingClientRect(), s = stage.getBoundingClientRect();
  box.style.right = Math.max(8, s.right - r.right + 12) + "px"; box.style.top = Math.min(r.bottom - s.top - 6, s.height - box.offsetHeight - 12) + "px";
}

export function layoutSettings(c) {
  const { place, $ } = c;
  place($("se-back"), 28, 95, 114, 100); place($("se-title"), 196, 186, 304, 90); place($("se-sound"), 112, 358, 262, 48);
  [467, 562, 656, 751].forEach((cy, i) => place($("se-r" + i), 88, cy - 42, 664, 84));
  place($("se-code"), 353, 888, 399, 62); place($("se-use"), 353, 964, 190, 64); place($("se-how"), 556, 964, 196, 64); place($("se-msg"), 353, 1042, 399, 50);
  // under the buttons: how many codes are waiting (where the result is not), and the two accounts the codes come out on
  place($("se-live"), 353, 1042, 399, 48); place($("se-ig"), 352, 1098, 196, 48); place($("se-tt"), 558, 1098, 196, 48);
  [["se-lang", 1237], ["se-tut", 1347], ["se-bug", 1457], ["se-acc", 1567], ["se-rate", 1677]].forEach(([id, cy]) => place($(id), 52, cy - 47, 738, 94));
  place($("se-priv"), 190, 1735, 460, 50);
}

export function renderSettings(c) {
  const { $, P, lang } = c, x = L[lang()];
  $("se-title").textContent = x.title; $("se-sound").textContent = x.sound;
  P.prefs = P.prefs || { s0: true, s1: true, s2: true, s3: false };
  x.rows.forEach((label, i) => {
    const r = $("se-r" + i), on = !!P.prefs["s" + i];
    r.innerHTML = `<span>${label}</span><i class="sw${on ? " on" : ""}"></i>`;
    r.onclick = () => { P.prefs["s" + i] = !P.prefs["s" + i]; if (i === 0) for (const k of [1, 2]) P.prefs["s" + k] = P.prefs.s0; c.saveP(); c.syncMusic(); renderSettings(c); };
  });
  $("se-code").placeholder = x.code; $("se-use-t").textContent = x.use; $("se-how").innerHTML = `<i>i</i><span>${x.how}</span>`; { const inp = $("se-code"), use = $("se-use"), sync = () => use.classList.toggle("dis", !inp.value.trim()); inp.addEventListener("input", sync); sync();
    // as in the app: typing again clears the last result, and the line of waiting codes comes back in its place
    if (!inp.dataset.clears) { inp.dataset.clears = "1"; inp.addEventListener("input", () => { $("se-msg").textContent = ""; }); } }
  const cl = LANGS.find((l) => l.code === lang()) || LANGS[0], flag = `${cl.flag} ${cl.label}`;
  const nav = (id, label, right) => { $(id).innerHTML = `<span>${label}</span><span>${right || ""}</span>`; };
  nav("se-lang", x.lang, flag); nav("se-tut", x.tut); nav("se-bug", x.bug); nav("se-acc", x.acc); nav("se-rate", x.rate);
  $("se-priv-t").textContent = "🛡 " + x.priv; $("se-ver").textContent = x.ver; $("se-priv").href = PRIV + "?lang=" + lang();
  // Wrong codes in a row (SettingsViewModel.miss): five, and the box rests for thirty seconds
  $("se-use").onclick = async () => {
    const code = $("se-code").value; if (!code.trim()) return;
    if (Date.now() < couponLockedUntil) { $("se-msg").textContent = S("coupon_error_wait"); return; }
    $("se-msg").textContent = "…";
    const r = await net.redeemCoupon(code).catch(() => ({ status: "network" }));
    if (r.status === "ok") {
      couponFails = 0; P.gold += r.gold; eco.addXp(P, r.xp, 0, false); c.saveP(); c.refreshHome();
      $("se-msg").textContent = [r.gold > 0 && S("coupon_won_gold", r.gold), r.xp > 0 && S("coupon_won_xp", r.xp), r.chests.length > 0 && S("coupon_won_chest")].filter(Boolean).join("  ·  ") || S("coupon_won_nothing");
      $("se-code").value = ""; showLiveCodes(c);
      // a win fades after five seconds (SettingsScreen), giving the line back to the waiting codes
      { const shown = $("se-msg").textContent; setTimeout(() => { if ($("se-msg").textContent === shown) $("se-msg").textContent = ""; }, 5000); }
      // each chest is opened right now, one opening scene after another
      const queue = [...r.chests], next = () => { const t = queue.shift(); if (t) openNow(c, t, next); }; next();
    } else {
      if (["notfound", "expired", "exhausted"].includes(r.status) && ++couponFails >= 5) { couponFails = 0; couponLockedUntil = Date.now() + 30000; }
      $("se-msg").textContent = S("coupon_error_" + ({ notfound: "not_found" }[r.status] || r.status));
      if (r.status === "used") showLiveCodes(c);
    }
  };
  $("se-how").onclick = () => couponHow(c);
  $("se-ig").href = SOCIAL.instagram; $("se-ig").innerHTML = IG_ICON + "<span>Instagram</span>";
  $("se-tt").href = SOCIAL.tiktok; $("se-tt").innerHTML = TT_ICON + "<span>TikTok</span>";
  showLiveCodes(c);
  $("se-lang").onclick = () => openLangMenu(c);
  $("se-tut").onclick = () => c.startTutorial();
  $("se-rate").onclick = () => window.open(RATE, "_blank", "noopener");
  $("se-bug").onclick = () => c.open("report"); $("se-acc").onclick = () => c.open("account");
}

let couponFails = 0, couponLockedUntil = 0;

let liveWatch = null, liveSync = () => {};
/** "2 aktif kod seni bekliyor!" (SettingsScreen's line): hidden while a result is shown in its place. */
async function showLiveCodes(c) {
  const n = await net.liveCouponCount(), el = c.$("se-live");
  if (n === null) { el.classList.add("hidden"); return; }
  const text = n > 1 ? S("coupon_active_many", n) : n === 1 ? S("coupon_active_one") : S("coupon_active_none");
  el.className = "se-live" + (n > 0 ? " hot" : "");
  el.innerHTML = `<i>${n > 0 ? "🔥" : "📣"}</i><span></span>`; el.querySelector("span").textContent = text;
  // the result of a try takes the line's place until the code box is typed in again
  const sync = () => el.classList.toggle("hidden", !!c.$("se-msg").textContent.trim());
  sync();
  if (!liveWatch) { liveWatch = new MutationObserver(() => liveSync()); liveWatch.observe(c.$("se-msg"), { childList: true, characterData: true, subtree: true }); }
  liveSync = sync;
}
// Instagram and TikTok logos from Simple Icons (CC0), the same as ic_social_*.xml in the app
const IG_ICON = '<svg viewBox="0 0 24 24"><path fill="#fff" d="M7.0301.084c-1.2768.0602-2.1487.264-2.911.5634-.7888.3075-1.4575.72-2.1228 1.3877-.6652.6677-1.075 1.3368-1.3802 2.127-.2954.7638-.4956 1.6365-.552 2.914-.0564 1.2775-.0689 1.6882-.0626 4.947.0062 3.2586.0206 3.6671.0825 4.9473.061 1.2765.264 2.1482.5635 2.9107.308.7889.72 1.4573 1.388 2.1228.6679.6655 1.3365 1.0743 2.1285 1.38.7632.295 1.6361.4961 2.9134.552 1.2773.056 1.6884.069 4.9462.0627 3.2578-.0062 3.668-.0207 4.9478-.0814 1.28-.0607 2.147-.2652 2.9098-.5633.7889-.3086 1.4578-.72 2.1228-1.3881.665-.6682 1.0745-1.3378 1.3795-2.1284.2957-.7632.4966-1.636.552-2.9124.056-1.2809.0692-1.6898.063-4.948-.0063-3.2583-.021-3.6668-.0817-4.9465-.0607-1.2797-.264-2.1487-.5633-2.9117-.3084-.7889-.72-1.4568-1.3876-2.1228C21.2982 1.33 20.628.9208 19.8378.6165 19.074.321 18.2017.1197 16.9244.0645 15.6471.0093 15.236-.005 11.977.0014 8.718.0076 8.31.0215 7.0301.0839m.1402 21.6932c-1.17-.0509-1.8053-.2453-2.2287-.408-.5606-.216-.96-.4771-1.3819-.895-.422-.4178-.6811-.8186-.9-1.378-.1644-.4234-.3624-1.058-.4171-2.228-.0595-1.2645-.072-1.6442-.079-4.848-.007-3.2037.0053-3.583.0607-4.848.05-1.169.2456-1.805.408-2.2282.216-.5613.4762-.96.895-1.3816.4188-.4217.8184-.6814 1.3783-.9003.423-.1651 1.0575-.3614 2.227-.4171 1.2655-.06 1.6447-.072 4.848-.079 3.2033-.007 3.5835.005 4.8495.0608 1.169.0508 1.8053.2445 2.228.408.5608.216.96.4754 1.3816.895.4217.4194.6816.8176.9005 1.3787.1653.4217.3617 1.056.4169 2.2263.0602 1.2655.0739 1.645.0796 4.848.0058 3.203-.0055 3.5834-.061 4.848-.051 1.17-.245 1.8055-.408 2.2294-.216.5604-.4763.96-.8954 1.3814-.419.4215-.8181.6811-1.3783.9-.4224.1649-1.0577.3617-2.2262.4174-1.2656.0595-1.6448.072-4.8493.079-3.2045.007-3.5825-.006-4.848-.0608M16.953 5.5864A1.44 1.44 0 1 0 18.39 4.144a1.44 1.44 0 0 0-1.437 1.4424M5.8385 12.012c.0067 3.4032 2.7706 6.1557 6.173 6.1493 3.4026-.0065 6.157-2.7701 6.1506-6.1733-.0065-3.4032-2.771-6.1565-6.174-6.1498-3.403.0067-6.156 2.771-6.1496 6.1738M8 12.0077a4 4 0 1 1 4.008 3.9921A3.9996 3.9996 0 0 1 8 12.0077"/></svg>';
const TT_ICON = '<svg viewBox="0 0 24 24"><path fill="#fff" d="M12.525.02c1.31-.02 2.61-.01 3.91-.02.08 1.53.63 3.09 1.75 4.17 1.12 1.11 2.7 1.62 4.24 1.79v4.03c-1.44-.05-2.89-.35-4.2-.97-.57-.26-1.1-.59-1.62-.93-.01 2.92.01 5.84-.02 8.75-.08 1.4-.54 2.79-1.35 3.94-1.31 1.92-3.58 3.17-5.91 3.21-1.43.08-2.86-.31-4.08-1.03-2.02-1.19-3.44-3.37-3.65-5.71-.02-.5-.03-1-.01-1.49.18-1.9 1.12-3.72 2.58-4.96 1.66-1.44 3.98-2.13 6.15-1.72.02 1.48-.04 2.96-.04 4.44-.99-.32-2.15-.23-3.02.37-.63.41-1.11 1.04-1.36 1.75-.21.51-.15 1.07-.14 1.61.24 1.64 1.82 3.02 3.5 2.87 1.12-.01 2.19-.66 2.77-1.61.19-.33.4-.67.41-1.06.1-1.79.06-3.57.07-5.36.01-4.03-.01-8.05.02-12.07z"/></svg>';
useAppTexts(L, { code: "coupon_hint", use: "coupon_use", how: "coupon_how_button", howBody: "coupon_how_body", close: "coupon_how_close" });
const SOCIAL = { instagram: "https://www.instagram.com/karalakapp", tiktok: "https://www.tiktok.com/@karalakapp" };
// ls_coupon_frame (one per language: the buttons are painted in): [w, h], then left/top/right/bottom of close, Instagram, TikTok and the "close" word (coupon_art.xml)
const COUPON_ART = { tr: [987, 1371, 841, 294, 966, 419, 150, 818, 852, 976, 150, 1004, 852, 1154, 360, 1199, 625, 1270], es: [1064, 1478, 887, 302, 1027, 442, 165, 854, 885, 1028, 165, 1046, 885, 1218, 395, 1255, 650, 1315], pt: [1064, 1478, 887, 302, 1027, 442, 165, 856, 885, 1030, 165, 1052, 885, 1225, 395, 1262, 650, 1322] };
/** "Kupon kodunu nasıl kazanırım?": the painted window in Turkish, Spanish and Portuguese, the plain one in English (as in the app). */
export function couponHow(c) {
  const lang = getLang(), art = COUPON_ART[lang], open = (u) => window.open(u, "_blank", "noopener");
  if (art) {
    const card = paintedCard(c.$("stage"), { art: "ls_coupon_frame_" + lang, w: art[0], h: art[1], cls: "cph" });
    const hit = (i, label, fn) => { const e = card.put("pc-btn", art.slice(i, i + 4), ""); e.setAttribute("role", "button"); e.setAttribute("aria-label", label); e.onclick = fn; };
    hit(2, S("coupon_how_close"), () => card.close()); hit(6, S("coupon_how_instagram"), () => open(SOCIAL.instagram));
    hit(10, S("coupon_how_tiktok"), () => open(SOCIAL.tiktok)); hit(14, S("coupon_how_close"), () => card.close());
    return card;
  }
  const body = document.createElement("div"); body.className = "cph-plain"; body.textContent = S("coupon_how_body");
  const foot = document.createElement("div"); foot.className = "cph-foot";
  let ov; foot.append(primary(S("coupon_how_instagram"), () => open(SOCIAL.instagram)), primary(S("coupon_how_tiktok"), () => open(SOCIAL.tiktok)), primary(S("coupon_how_close"), () => ov.close(), "cream"));
  ov = appWindow(c.$("stage"), { title: S("coupon_how_title"), body, footer: foot });
  return ov;
}
