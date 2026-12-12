import { isCorrect } from "./matcher.js";
import * as net from "./firebase.js";
import { checkStreak, dailyRescue } from "./streak.js";
import { paintXpEvent } from "./xpevent.js";
import { initPhoneBack } from "./phoneback.js";
import { renderResult, loadResultStrings } from "./result.js";
import { loadChat, chatText } from "./chat.js";
import { loadRunes, layoutRunes, renderRunes, effect as runeFx, has as runeHas, applyRuneConfig, anyAffordable } from "./runes.js";
import * as eco from "./economy.js";
import { layoutReport, renderReport } from "./report.js";
import { layoutChests, renderChests, award as awardChest, wonDialog } from "./chests.js";
import { todayEpoch, msToMidnight, dailyWords, state as dailyState, record as dailyRecord } from "./daily.js";
import { drawFxStroke } from "./penfx.js";
import { openPenPicker, openFramePicker, openNickEdit } from "./picker.js";
import { setPrefs, sfx, vibrate, initAudio, syncMusic } from "./audio.js";
import { layoutOnline, renderFinished, renderEntry, renderCreate, renderJoin, leaveLobby, submitAndWait, joinWithCode, joinErrorText, quickInvite } from "./online.js";
import { openDuels, stopDuels, renderDuels, openCreateDuel, recordReceived as duelReceived } from "./duel.js";
import { layoutFriends, openFriends, renderFriends, stop as stopFriends } from "./friends.js";
import { loadWorlds, layoutWorlds, renderWorlds, layoutMap, renderMap, mixFor, starsFor, recordLevel, currentWorld } from "./levels.js";
import { layoutAccount, renderAccount } from "./account.js";
import { layoutOffline, renderOffline } from "./offline.js";
import { setLang, loadStrings, S, useAppTexts, LANGS, fmtNum, locale } from "./i18n.js";
import { syncNow, scheduleBackup } from "./sync.js";
import { openRankLadder } from "./ranks.js";
import { startSearch, stopSearch } from "./search.js";
import { exitDialog, appOnlyDialog, sparkFlight, PLAY_URL } from "./ui.js";
import { makeGhostRun, loadGhostNames, parseGhostId, ghostPenFor } from "./ghost.js";
import { needsPrompt as legalNeeded, childMode, adultOnly, openAgeGate } from "./agegate.js";
import { checkPenalties, lockGate } from "./penalty.js";
import { checkStreakPrompt } from "./fstreak.js";
import { layoutBreak, startBreak, stopBreak } from "./brk.js";
import { loadLeague, layoutLeague, renderLeague, periodId } from "./league.js";
import { loadAchievements, layoutAchievements, renderAchievements, recordRound as achRound } from "./achievements.js";
import { layoutSettings, renderSettings } from "./settings.js";
import { loadStoreData, layoutStore, renderStore, frameRing, frameById, penById, frameList as frameListSafe } from "./store.js";

const WORD_COUNT = 10, POINTS = 5, SPEED_BONUS = 2, SPEED_MS = 3000;
const DRAW_SECONDS = { EASY: 5, MEDIUM: 7, HARD: 10 };
const GUESS_BASE = { EASY: 8, MEDIUM: 10, HARD: 12 };
const guessSeconds = (w) => Math.min(13, (GUESS_BASE[w.difficulty] ?? 10) + Math.max(0, [...w.text].filter((c) => /\p{L}/u.test(c)).length - 10));
const HOME_SAFE_TOP = 36, HOME_SAFE_H = 1664; // art rows of the home scene that must stay on screen
const ART_W = 841, ART_H = 1870;

const T = {
  tr: { tag: "Çiz, ezberle,\ntahmin et!", start: "OYNA", note: "Android ve tarayıcı oyuncularıyla eşleş", next: "Bitir", ok: "Gönder",
        guess: "Tahmin et", result: "Sonuç", timeJ: "+Süre", hintT: "İpucu", firstT: "İlk harf", countT: "Harf sayısı", skipT: "Geç", found: "Harika!\nEşleşme bulundu.", startIn: (n) => `Maç ${n} saniye sonra başlıyor`, tip1: (n) => `İkiniz de aynı ${n} kelimeyi çizeceksiniz`, tip2: "Puanlar maç sonunda karşılaştırılır", tip3: "Rahat ol, keyfini çıkar!", wTitle: "Karalak'a hoş geldin!", wBody: "Kısa bir deneme yapalım. Sana 3 kelime vereceğim, sen çizeceksin. Sonra çizimlerini sana geri göstereceğim, sen de ne olduğunu hatırlayacaksın. Hepsi bu!", wGo: "Hadi başlayalım", wSkip: "Eğitimi atla", finT: "İşte bu kadar! 🎉", finB: "Artık çizmeyi de hatırlamayı da biliyorsun. Hediye olarak her jokerden 3'er hakkın hesabına eklendi. Kalemin hazır, bol şans!", finBtn: "Oynamaya başla", searching: "Rakip aranıyor…", searchSub: "Birisi senin gibi çizerken bulunuyor", again: "TEKRAR OYNA", nextLevel: "Sonraki Bölüm", lobbyHome: "ANA SAYFA", noOpp: "Şu an rakip bulunamadı",
        you: "Sen", win: "Kazandın!", lose: "Kaybettin", draw: "Berabere", leaveQ: "Odadan ayrılmak istiyor musun?", leave: "Oyundan çıkılsın mı?", yes: "Çık", no: "Kal",
        mine: "Çizimlerin", tiles: { online: "Arkadaşınla Yarış", quick: "Hızlı Eşleş", offline: "Çevrimdışı Oyna", levels: "Bölümler", friends: "Arkadaşlar", ach: "Başarımlar", league: "Aylık Lig", store: "Mağaza", settings: "Ayarlar" }, goldLbl: "Klasik", adGold: "+500 Altın", daily: "Günün Meydan Okuması", adChest: "Ücretsiz Kasa", dailyPlay: "ŞİMDİ OYNA", dailyDone: "Bugünkü meydan okumayı bitirdin!", lvl: "Seviye", toNext: (n, l) => `Sv. ${l} için ${n} XP`, soon: "Çok yakında", appOnly: "Uygulamada", ok: "Tamam", langTitle: "Dil",  theirs: "Rakibin çizimleri", pts: "puan", file: "words_tr.json", ph: "Cevabın…" },
  en: { tag: "Draw, memorize,\nguess!", start: "PLAY", note: "Match with Android and browser players", next: "Done", ok: "Send",
        guess: "Guess", result: "Result", timeJ: "+Time", hintT: "Hint", firstT: "First letter", countT: "Letters", skipT: "Skip", found: "Great!\nMatch found.", startIn: (n) => `Match starts in ${n} seconds`, tip1: (n) => `You'll both draw the same ${n} words`, tip2: "Scores are compared when the match ends", tip3: "Relax and enjoy the game!", wTitle: "Welcome to Karalak!", wBody: "Let's try a quick practice. I'll give you 3 words to draw. Then I'll show your drawings back and you'll remember what they were. That's it!", wGo: "Let's start", wSkip: "Skip tutorial", finT: "That's it! 🎉", finB: "You now know how to draw and remember. As a gift, 3 of each joker were added to your account. Your pen is ready, good luck!", finBtn: "Start playing", searching: "Finding an opponent…", searchSub: "Looking for someone who draws like you", again: "PLAY AGAIN", nextLevel: "Next Level", lobbyHome: "HOME", noOpp: "No opponent found right now",
        you: "You", win: "You win!", lose: "You lose", draw: "Draw", leaveQ: "Leave the room?", leave: "Leave the game?", yes: "Leave", no: "Stay",
        mine: "Your drawings", tiles: { online: "Race a Friend", quick: "Quick Match", offline: "Play Offline", levels: "Levels", friends: "Friends", ach: "Achievements", league: "Monthly League", store: "Store", settings: "Settings" }, goldLbl: "Classic", adGold: "+500 Gold", daily: "Daily Challenge", adChest: "Free Chest", dailyPlay: "PLAY NOW", dailyDone: "You finished today's challenge!", lvl: "Level", toNext: (n, l) => `${n} XP to Lv. ${l}`, soon: "Coming soon", appOnly: "In the app", ok: "OK", langTitle: "Language",  theirs: "Opponent's drawings", pts: "pts", file: "words_en.json", ph: "Your answer…" },
  pt: { tag: "Desenhe, memorize,\nadivinhe!", start: "JOGAR", note: "Jogue com quem está no Android e no navegador", next: "Pronto", ok: "Enviar",
        guess: "Adivinhar", result: "Resultado", timeJ: "+Tempo", hintT: "Dica", firstT: "Primeira letra", countT: "Letras", skipT: "Pular", found: "Ótimo!\nRival encontrado.", startIn: (n) => `A partida começa em ${n} segundos`, tip1: (n) => `Vocês dois vão desenhar as mesmas ${n} palavras`, tip2: "As pontuações são comparadas no fim da partida", tip3: "Relaxe e aproveite o jogo!", wTitle: "Bem-vindo ao Karalak!", wBody: "Vamos fazer um teste rápido. Vou te dar 3 palavras para desenhar. Depois vou te mostrar seus desenhos e você lembra o que eram. É só isso!", wGo: "Vamos lá", wSkip: "Pular tutorial", finT: "Pronto! 🎉", finB: "Agora você sabe desenhar e lembrar. De presente, 3 de cada curinga foram adicionados à sua conta. Seu lápis está pronto, boa sorte!", finBtn: "Começar a jogar", searching: "Procurando um rival…", searchSub: "Buscando alguém que desenhe como você", again: "JOGAR DE NOVO", nextLevel: "Próxima Fase", lobbyHome: "INÍCIO", noOpp: "Nenhum rival encontrado agora",
        you: "Você", win: "Você venceu!", lose: "Você perdeu", draw: "Empate", leaveQ: "Sair da sala?", leave: "Sair do jogo?", yes: "Sair", no: "Ficar",
        mine: "Seus desenhos", tiles: { online: "Jogar com Amigos", quick: "Partida Rápida", offline: "Jogar Offline", levels: "Fases", friends: "Amigos", ach: "Conquistas", league: "Liga Mensal", store: "Loja", settings: "Ajustes" }, goldLbl: "Clássico", adGold: "+500 de Ouro", daily: "Desafio Diário", adChest: "Baú Grátis", dailyPlay: "JOGAR AGORA", dailyDone: "Você terminou o desafio de hoje!", lvl: "Nível", toNext: (n, l) => `${n} XP até o Nv. ${l}`, soon: "Em breve", appOnly: "No app", ok: "OK", langTitle: "Idioma",  theirs: "Desenhos do rival", pts: "pts", file: "words_pt.json", ph: "Sua resposta…" },
  es: { tag: "¡Dibuja, memoriza,\nadivina!", start: "JUGAR", note: "Juega con quienes están en Android y en el navegador", next: "Listo", ok: "Enviar",
        guess: "Adivinar", result: "Resultado", timeJ: "+Tiempo", hintT: "Pista", firstT: "Primera letra", countT: "Letras", skipT: "Saltar", found: "¡Genial!\nRival encontrado.", startIn: (n) => `La partida empieza en ${n} segundos`, tip1: (n) => `Los dos dibujarán las mismas ${n} palabras`, tip2: "Los puntajes se comparan al terminar la partida", tip3: "¡Relájate y disfruta el juego!", wTitle: "¡Bienvenido a Karalak!", wBody: "Hagamos una prueba rápida. Te daré 3 palabras para dibujar. Luego te mostraré tus dibujos y tú recuerdas qué eran. ¡Eso es todo!", wGo: "Vamos", wSkip: "Saltar tutorial", finT: "¡Listo! 🎉", finB: "Ya sabes dibujar y recordar. De regalo, se agregaron 3 de cada comodín a tu cuenta. Tu lápiz está listo, ¡buena suerte!", finBtn: "Empezar a jugar", searching: "Buscando un rival…", searchSub: "Buscando a alguien que dibuje como tú", again: "JUGAR DE NUEVO", nextLevel: "Siguiente Nivel", lobbyHome: "INICIO", noOpp: "No se encontró ningún rival ahora",
        you: "Tú", win: "¡Ganaste!", lose: "Perdiste", draw: "Empate", leaveQ: "¿Salir de la sala?", leave: "¿Salir del juego?", yes: "Salir", no: "Quedarme",
        mine: "Tus dibujos", tiles: { online: "Jugar con Amigos", quick: "Partida Rápida", offline: "Jugar sin Conexión", levels: "Niveles", friends: "Amigos", ach: "Logros", league: "Liga Mensual", store: "Tienda", settings: "Ajustes" }, goldLbl: "Clásico", adGold: "+500 de Oro", daily: "Desafío Diario", adChest: "Cofre Gratis", dailyPlay: "JUGAR AHORA", dailyDone: "¡Terminaste el desafío de hoy!", lvl: "Nivel", toNext: (n, l) => `${n} XP para Nv. ${l}`, soon: "Próximamente", appOnly: "En la app", ok: "OK", langTitle: "Idioma",  theirs: "Dibujos del rival", pts: "pts", file: "words_es.json", ph: "Tu respuesta…" },
};
// the joker row's words are the app's own (GuessScreen: guess_tile_hint, the jokers' short names, skip_guess)
useAppTexts(T, { hintT: "guess_tile_hint", firstT: "joker_first_letter_short", countT: "joker_letter_count_short", skipT: "skip_guess" });
const $ = (id) => document.getElementById(id);
// a saved choice, else the browser's language when the game has it, else English (Turkish when the browser says nothing)
let lang = (() => { const q = new URLSearchParams(location.search).get("lang"); if (LANGS.includes(q)) return q; // karalak.com/?lang=pt (hreflang links, shared links)
  let s = null; try { s = localStorage.getItem("lang"); } catch {} if (LANGS.includes(s)) return s; const n = (navigator.language || "tr").slice(0, 2).toLowerCase(); return LANGS.includes(n) ? n : "en"; })();
/** One text in the game's language from a { tr, en, pt, es } set (English when a language is missing). */
const inLang = (o) => o[lang] || o.en;
let words = [], round = [], idx = 0, current = "home", u = 1;
let bonusTimer = null, dTimer = null, gTimer = null, tool = "pen", score = 0, shownAt = 0;
const t = () => T[lang] || T.en;

// ---------- layout (art units: the paintings are 841 wide) ----------
const stage = $("stage");
let leagueLoaded = false, reportLoaded = false;
const ctx = {
  runeFx: (fx) => runeFx(P, fx), runeHas: (fx) => runeHas(P, fx),
  /**
   * Pays an online room round once its ranking is known (OnlineResultViewModel): the room gold with the room runes, the
   * match XP (8, +25 for a win), and a chest for the winner. The per-word XP was paid when the round ended.
   */
  grantOnline: (players, hostUid, myUid) => {
    const me = players.find((p) => p.uid === myUid); if (!me) return null;
    const place = [...players].sort((a, b) => b.totalScore - a.totalScore).findIndex((p) => p.uid === myUid) + 1;
    const tied = place === 1 && players.filter((p) => p.totalScore === me.totalScore).length > 1;
    const won = place === 1 && !tied && players.length >= 2;
    const raw = eco.roomRaw(me.correctCount || 0, won);
    // Dostluk Bağı: +50% once a day, spent only on a round that pays something.
    const best = raw > 0 && runeHas(P, "BEST") && P.bestDay !== todayEpoch(); if (best) P.bestDay = todayEpoch();
    const g = eco.roomGold({ fx: (k) => runeFx(P, k), correctCount: me.correctCount || 0, won, asHost: hostUid === myUid, bestFriendBonus: best });
    P.gold += g.total;
    const matchXp = Math.round((eco.ONLINE_MATCH_XP + (won ? eco.ONLINE_WIN_XP : 0)) * xpEventOnly);
    ctx.lastXp = (ctx.lastXp || 0) + eco.addXp(P, matchXp, runeFx(P, "XP"));
    ctx.lastGold = g.total; ctx.lastRune = g.runeBonus;
    let chest; if (place === 1 && !tied) chest = awardChest(P, (k) => runeHas(P, k)) || null;
    saveP(); refreshHome();
    if (chest !== undefined) setTimeout(() => wonDialog(ctx, chest), 900);
    return { won, place, gold: g };
  },
  current: () => current, myPeriodXp: () => (P.periodId === periodId() ? P.periodXp || 0 : 0),
  $, get P() { return P; }, saveP: () => saveP(), lang: () => lang, place: (...x) => place(...x), u: () => u, stageH: () => stage.getBoundingClientRect().height, fillH: () => (safeRows[current] ? safeRows[current].b * u : stage.getBoundingClientRect().height),
  quickMessage: (w) => quickMessage(w),
  inviteFriend: async (f) => { if (!(await lockGate(ctx, () => ctx.inviteFriend(f)))) return; if (!(await quickInvite(ctx, f))) return; stopFriends(); show("onw"); },
  sfx, paint: (...a) => paint(...a), fitCanvas: (c) => fitCanvas(c),
  kind: () => kind, addRow: (...a) => addRow(...a), startOnlineGame: (r, cd) => startOnlineGame(r, cd),
  pickRoomWords: (r) => pickRoomWords(r), startOffline: (o) => startOffline(o),
  startTutorial: () => playTutorial(), homeGain: (g, x) => homeGain(g, x), openDuel: (opp) => openCreateDuel(ctx, opp), startDuelChallenge: (opp, n) => startDuel({ mode: "new", opp }, n), playDuel: (d) => startDuel({ mode: "play", duel: d }),
  fit: () => fitAll(), layout: () => layout(), relayout: () => { delete safeRows[current]; layout(); }, // a widget that appears below the visible window would be taken for a list that may shrink: measure the page afresh
  syncMusic: () => syncMusic(), refreshHome: () => refreshHome(), show: (id) => show(id),
  playLevel: (w, l) => startLevel(w, l),
  fit: () => fitAll(),
  setLang: (l) => { lang = l; applyLang(); if (current === "settings") renderSettings(ctx); },
  open: (id) => { if (id === "report") reportLoaded = false; show(id); },
  levelOf: (xp) => { const lv = levelFor(xp), fl = xpFor(lv), ce = lv >= 100 ? fl : xpFor(lv + 1); return { level: lv, into: xp - fl, span: ce - fl, frac: ce > fl ? (xp - fl) / (ce - fl) : 1, max: lv >= 100 }; },
  info: (text) => msg(text),
  // Sign-out wipes what belongs to the account (SettingsRepository.clearAccountScopedState); sounds, language and the tutorial stay.
  resetProgress() { const keep = { prefs: P.prefs, tutorialDone: P.tutorialDone }; const fresh = JSON.parse(JSON.stringify(DEFAULT_P)); for (const k of Object.keys(P)) delete P[k]; Object.assign(P, fresh, keep); P.nick = S("default_nickname"); saveP(); refreshHome(); },
  // PaintedConfirmDialog: a question with the app's own title, its quiet button's words (o.no) and a red confirm for what cannot be undone (o.danger)
  confirm(text, yes, onYes, o = {}) {
    $("dlg-title").hidden = !o.title; $("dlg-title").textContent = o.title || ""; $("dlg-yes").classList.toggle("danger", !!o.danger);
    $("dlg-text").textContent = text; $("dlg-extra").replaceChildren(); $("dlg-no").style.display = o.alone ? "none" : ""; $("dlg-no").textContent = o.no || S("report_drawing_cancel"); $("dlg-yes").style.display = ""; $("dlg-yes").textContent = yes;
    $("dialog").classList.remove("hidden");
    $("dlg-yes").onclick = () => { $("dialog").classList.add("hidden"); onYes(); };
    $("dlg-no").onclick = () => $("dialog").classList.add("hidden");
  },
};
// ---------- player (web-local progress; the account's level comes from Google sign-in later) ----------
// [from level, emoji, the rank name's app string]
const RANKS = [[1, "✏️", "rank_karalamaci"], [20, "🖊️", "rank_cirak"], [40, "🖌️", "rank_ressam"], [60, "🎨", "rank_usta_ressam"], [80, "🖼️", "rank_sanatci"], [100, "👑", "rank_buyuk_usta"]];
const xpFor = (lv) => { const n = Math.max(0, lv - 1); return 25 * n * n + 75 * n; };
const levelFor = (xp) => { let l = 1; while (l < 100 && xp >= xpFor(l + 1)) l++; return l; };
const DEFAULT_P = { nick: "", xp: 0, gold: 0, runes: {}, owned: [], pen: "CLASSIC", frame: "SCRIBBLER", jokers: {}, claimed: [], daily: { last: -1, streak: 0, best: 0, result: null }, levels: {}, stats: { games: 0, score: 0, words: 0, perfect: 0, wins: 0, streak: 0, best: 0, last: "" } };
let P = JSON.parse(JSON.stringify(DEFAULT_P));
try { P = { ...P, ...JSON.parse(localStorage.getItem("player") || "{}") }; } catch {}
P.prefs = P.prefs || { s0: true, s1: true, s2: true, s3: false }; setPrefs(() => P.prefs); initAudio();
const saveP = () => { try { localStorage.setItem("player", JSON.stringify(P)); } catch {} try { scheduleBackup(ctx); } catch {} };
if (!P.nick) { P.nick = "Karalak" + Math.floor(1000 + Math.random() * 9000); saveP(); }
function place(el, x, y, w, h) {
  const s = el.style;
  s.left = x * u + "px"; s.top = y * u + "px";
  if (w != null) s.width = w * u + "px";
  if (h != null) s.height = h * u + "px";
}
let fullH = 0, kbdH = 0, lastVp = "";
const typingEl = () => { const a = document.activeElement; return a && /^(INPUT|TEXTAREA)$/.test(a.tagName) ? a : null; };
/** While a text field has the keyboard up, the painted scene keeps the size it had without it (kbdH = what is left of the window); layoutOnce then slides the scene so the field stays in view. */
/** The notch and the home indicator (0 in a normal browser tab): the scene stays between them while the backdrop paints under them. */
let insets = null, insetsAt = 0;
function safeInsets() {
  const n = performance.now(); if (insets && n - insetsAt < 400) return insets;
  const e = document.getElementById("safe"), cs = e && getComputedStyle(e);
  insets = cs ? { t: parseFloat(cs.paddingTop) || 0, b: parseFloat(cs.paddingBottom) || 0, l: parseFloat(cs.paddingLeft) || 0, r: parseFloat(cs.paddingRight) || 0 } : { t: 0, b: 0, l: 0, r: 0 };
  insetsAt = n; return insets;
}
function viewport() {
  const v0 = window.visualViewport, si = safeInsets(), h = (v0 ? v0.height : innerHeight) - si.t - si.b;
  const v = v0 && { width: v0.width - si.l - si.r, height: h, offsetLeft: v0.offsetLeft + si.l, offsetTop: v0.offsetTop + si.t };
  kbdH = 0;
  if (!typingEl()) fullH = Math.max(h, 0);
  else if (fullH && h < fullH * 0.85 && !["guess", "result", "res2", "lvmap"].includes(current)) { kbdH = h; return { w: v ? v.width : innerWidth - si.l - si.r, h: fullH, ox: v ? v.offsetLeft : si.l, oy: v ? v.offsetTop : si.t }; }
  return { w: v ? v.width : innerWidth - si.l - si.r, h, ox: v ? v.offsetLeft : si.l, oy: v ? v.offsetTop : si.t };
}
/** Art rows that must stay on screen for each scene: home is fixed by hand, the others come from where their widgets end (see layout). */
const safeRows = { home: { t: HOME_SAFE_TOP, b: HOME_SAFE_TOP + HOME_SAFE_H } };
const SAFE_TOP = 24, SAFE_BELOW = 60, SAFE_BELOW_OF = { settings: 16 };
/** Scenes whose side gap is closed by stretching only the outer slice of the painted scene (the sides carry card fragments, so a mirror would repeat them); widgets and the middle keep their true proportions. */
const SIDE_SLICE = { account: 0.045 };
/** Scenes with a painted wider version: the old scene sits inside it at (x0..x1) of w x h source pixels, so the gap beside the art shows more painting at true scale, nothing stretched. */
const wideReady = new Set();
const WIDE = {
  home: { src: "img/bg_home_wide.webp", x0: 92, x1: 844, y0: 0, w: 940, h: 1672 },
  settings: { src: "img/bg_settings_wide.webp", x0: 109, x1: 831, y0: 4, w: 941, h: 1672 },
  offs: { src: "img/bg_offline_wide.webp", x0: 114, x1: 840, y0: -6, w: 941, h: 1672 },
  onc: { src: "img/bg_offline_wide.webp", x0: 114, x1: 840, y0: -6, w: 941, h: 1672 },
  onw: { src: "img/bg_lobby_wide.webp", x0: 90, x1: 792, y0: 0, w: 941, h: 1672 },
  onfin: { src: "img/bg_lobby_wide.webp", x0: 90, x1: 792, y0: 0, w: 941, h: 1672 },
};
/** Every back button sits in the same spot of the window, with the same size, whatever the painted scene behind it does. */
function pinBack() {
  const b = document.querySelector("#" + current + " [id$='-back']"); if (!b || ["g-back", "d-back", "r-back", "ak-back"].includes(b.id)) return; // the in-game headers are painted around their own button
  const { w: vw, oy, ox } = viewport(), k = Math.round(Math.max(46, Math.min(72, 0.13 * Math.min(vw, 560))));
  const left = (vw - Math.min(vw, 560)) / 2 + Math.max(8, vw * 0.02);
  b.style.cssText += `;position:fixed;left:${ox + left}px;top:calc(${oy}px + max(10px, env(safe-area-inset-top)));width:${k}px;height:${k}px`;
}
function layoutOnce() { layoutScene(); pinBack(); }
function layoutScene() {
  const { w: vw, h: vh, ox, oy } = viewport();
  lastVp = [vw, vh, ox, oy, kbdH].join();
  const s = stage.style;
  let W, H;
  const sf = safeRows[current];
  if (current === "guess" || current === "result" || current === "res2" || current === "lvmap") { W = Math.min(vw, 560); H = vh; }
  else if (sf) {
    // Fill the width as far as the painted scene allows: only decor above and below the widgets may fall off the screen.
    const uFit = Math.min(vw / ART_W, vh / ART_H), uSafe = Math.min(vw / ART_W, vh / (sf.b - sf.t));
    u = Math.max(uFit, uSafe); W = u * ART_W; H = u * ART_H;
  }
  else { W = Math.min(vw, vh * ART_W / ART_H); H = W * ART_H / ART_W; }
  u = W / ART_W;
  stage.style.transform = ""; const Wv = W;
  s.width = W + "px"; s.height = H + "px"; s.left = (vw - W) / 2 + ox + "px";
  s.top = oy + (H <= vh ? (vh - H) / 2 : sf ? Math.min(0, Math.max(vh - H, vh / 2 - (sf.t + sf.b) / 2 * u)) : (vh - H) / 2) + "px";
  stage.style.setProperty("--u", u + "px");
  if (kbdH) { // the keyboard covers the lower part of the window: slide the scene up just enough to keep the field being typed in visible
    const r = typingEl()?.getBoundingClientRect();
    // a field in the lower part goes up to about a quarter of the visible height, so the button under it stays in view too
    if (r && r.bottom > oy + kbdH - 100) { const shift = Math.max(0, r.top - (oy + Math.max(8, kbdH * 0.28))); s.top = parseFloat(s.top) - shift + "px"; }
  }
  paintEdges(Wv, H, (vw - Wv) / 2, parseFloat(s.top));
  if (!$("tut-spot").classList.contains("coach")) place($("tut-card"), 70, 250, 700, 360);
  if (current === "home") {
    place($("h-gold"), 97.3, 267.8, 140.6, 46.7); place($("h-runes"), 520, 86, 240, 214); place($("h-rbadge"), 682, 84, 70, 70);
    // the writing of the two top chips sits in the painted dark well, right of its icon (the coin, the pencil)
    place($("h-pen"), 320.8, 266.2, 173.3, 46.7);
    place($("h-avatar"), 66, 361, 138, 138);
    place($("h-xpbadge"), 363, 770, 120, 38); place($("h-xpbanner"), 62, 8, 717, 239); // (the sign sits by the event it shows: xpevent.js)
    place($("h-name"), 224, 357, 556, 42);
    place($("h-rank"), 222, 400, 266, 47);
    place($("h-xpnext"), 496, 406, 284, 40);
    place($("h-bar"), 222, 452, 550, 40);
    place($("h-veil-gold"), 34, 538, 196, 216); place($("h-veil-chest"), 616, 538, 192, 216);
    layoutChests(ctx);
    place($("h-dcard"), 236, 538, 372, 218); place($("h-dmul"), 256, 630, 104, 46); place($("h-dpips"), 394, 628, 200, 48); place($("h-dplay"), 264, 688, 332, 56); place($("h-gain-gold"), 110, 226, 140, 46); place($("h-gain-xp"), 540, 396, 240, 54); place($("h-dcount"), 262, 692, 142, 48); place($("h-ddone"), 410, 690, 188, 50);
    place($("h-ttl-gold"), 40, 648, 186, 50); place($("h-ttl-daily"), 384, 546, 214, 80); place($("h-ttl-chest"), 620, 640, 190, 66);
    place($("h-soon-gold"), 56, 704, 154, 36); place($("h-soon-chest"), 640, 704, 150, 36);
    const T = [["online", 30, 776, 258, 236, 50, 928, 274, 1006], ["quick", 294, 776, 258, 236, 330, 940, 520, 986], ["offline", 558, 776, 258, 236, 578, 928, 798, 1006],
      ["levels", 30, 1018, 258, 186, 50, 1142, 268, 1188], ["friends", 294, 1018, 258, 186, 320, 1142, 526, 1188], ["ach", 558, 1018, 258, 186, 584, 1142, 792, 1188],
      ["league", 30, 1210, 258, 188, 50, 1332, 268, 1380], ["store", 294, 1210, 258, 188, 340, 1332, 510, 1380], ["settings", 558, 1210, 258, 188, 590, 1332, 786, 1380]];
    for (const [id, x, y, w, h, lx0, ly0, lx1, ly1] of T) { place($("tl-" + id), x, y, w, h); place($("tx-" + id), lx0, ly0, lx1 - lx0, ly1 - ly0); }
  } else if (current === "store") {
    layoutStore(ctx); renderStore(ctx);
  } else if (current === "onl" || current === "onj" || current === "onc" || current === "onw" || current === "onfin") {
    layoutOnline(ctx);
    if (current === "onfin") renderFinished(ctx);
    if (current === "onl") renderEntry(ctx, freshScreen); else if (current === "onj") renderJoin(ctx); else if (current === "onc") renderCreate(ctx);
  } else if (current === "offs") {
    layoutOffline(ctx); renderOffline(ctx);
  } else if (current === "friends") {
    layoutFriends(ctx); renderFriends(ctx);
  } else if (current === "worlds") {
    layoutWorlds(ctx); renderWorlds(ctx);
  } else if (current === "lvmap") {
    renderMap(ctx);
  } else if (current === "account") {
    layoutAccount(ctx); renderAccount(ctx);
  } else if (current === "welcome") {
    // WelcomeScene.kt: the orange button WITH its leaves is a picture of its own (tutorial_welcome_button) over the cleaned spot of the scene
    place($("w-title"), 126, 830, 590, 68); place($("w-body"), 104, 934, 634, 196); place($("w-go"), 82.5, 1151.2, 678.3, 176.7); place($("w-skip"), 200, 1334, 442, 90);
  } else if (current === "runes") {
    layoutRunes(ctx); renderRunes(ctx, !freshScreen);
  } else if (current === "report") {
    layoutReport(ctx); renderReport(ctx, !reportLoaded); reportLoaded = true;
  } else if (current === "brk") {
    layoutBreak(ctx);
  } else if (current === "duels") {
    place($("du-back"), 20, 40, 110, 106); $("du-scroll").style.height = ctx.fillH() - 370 * u + "px"; renderDuels(ctx);
  } else if (current === "league") {
    layoutLeague(ctx); renderLeague(ctx, !leagueLoaded); leagueLoaded = true;
  } else if (current === "ach") {
    layoutAchievements(ctx); renderAchievements(ctx);
  } else if (current === "settings") {
    layoutSettings(ctx); renderSettings(ctx);
  } else if (current === "draw") {
    place($("d-back"), 28, 82, 99, 96);
    place($("d-prog"), 152, 88, 296, 82);
    place($("d-ring"), 712, 82, 98, 98); place($("d-music"), 593, 88, 97, 82);
    place($("d-word"), 125, 232, 445, 112);
    place($("d-line"), 235, 343, 250, 8);
    place($("d-canvas"), 36, 438, 770, 948);
    // toolRects of DrawingScreen.kt: the painted plates in bg_draw
    [["t-pen", 44, 1431, 103, 98], ["t-erase", 166, 1432, 101, 97], ["t-undo", 290, 1432, 101, 97], ["t-clear", 415, 1432, 100, 97]].forEach(([id, x, y, w, h]) => place($(id), x, y, w, h));
    placeNext();
    fitCanvas($("pad"));
    paintLive();
  } else if (current === "guess") {
    // GuessScreen.kt: bg_guess in three bands. The header pills start 8 dp under the top (art y 125), the bottom of the window is
    // art y 1630 (the app's keyboard-up layout), and only the plain paper between y 430 and 1000 stretches; on a short window the
    // bands give up paper rows first (PaintedBands.fit: the bottom band's start down to 1230, then the top band's end up to 360).
    const topFrom = Math.max(0, 125 - 8 / u), bottomTo = 1630;
    const need = (430 - topFrom) + (bottomTo - 1000), have = H / u, short0 = Math.max(0, need - have);
    const fromBot = Math.min(short0, 1230 - 1000), fromTop = Math.min(short0 - fromBot, 430 - 360);
    const topEnd = 430 - fromTop, botStart = 1000 + fromBot;
    const botH = (bottomTo - botStart) * u, topH = (topEnd - topFrom) * u;
    const midH = Math.max(0, H - topH - botH);
    const sl = (el, top, h, srcY, srcH) => {
      el.style.top = top + "px"; el.style.left = "0"; el.style.width = W + "px"; el.style.height = h + "px";
      el.style.backgroundSize = `${W}px ${srcH ? h / srcH * ART_H : u * ART_H}px`;
      el.style.backgroundPosition = `0 ${-srcY * (srcH ? h / srcH : u)}px`;
    };
    sl($("g-bgtop"), 0, topH, topFrom, topEnd - topFrom);
    sl($("g-bgmid"), topH, midH + 1, topEnd, botStart - topEnd);
    sl($("g-bgbot"), topH + midH, botH, botStart, bottomTo - botStart);
    const fb = (v) => H - (bottomTo - v) * u; // yBottom: art y measured from the bottom edge
    const ty = (v) => (v - topFrom) * u; // yTop
    const P = (el, x, y, w, h) => { const s2 = el.style; s2.left = x * u + "px"; s2.top = y + "px"; s2.width = w * u + "px"; s2.height = h + "px"; };
    P($("g-back"), 15, ty(122), 90, 80 * u);
    P($("g-prog"), 118, ty(124), 106, 70 * u);
    P($("g-music"), 243, ty(124), 72, 66 * u);
    P($("g-xp"), 332, ty(124), 179, 70 * u); P($("g-bonus"), 522, ty(121), 194, 82 * u);
    P($("g-ring"), 733, ty(120), 84, 84 * u);
    [["jt-ad", 27, 184], ["jt-first", 228, 185], ["jt-count", 428, 186], ["jt-skip", 630, 180]].forEach(([id, x0, w]) => P($(id), x0, fb(1440), w, 162 * u));
    P($("g-canvas"), 44, ty(286), 754, Math.max(60, fb(1272) - ty(286)));
    $("g-dog").style.display = "none"; // the new bg_guess has no pup at the paper's foot
    P($("g-form"), 0, fb(1303), 841, 106 * u);
    const inp = $("g-input"); inp.style.left = 60 * u + "px"; inp.style.top = 4 * u + "px"; inp.style.width = 468 * u + "px"; inp.style.height = 90 * u + "px";
    const ok = $("g-ok"); ok.style.left = 568 * u + "px"; ok.style.top = 0; ok.style.width = 240 * u + "px"; ok.style.height = 104 * u + "px";
    fitCanvas($("view"));
    paintGuess();
  } else if (current === "found") {
      const s = 1.2;
      place($("f-title"), 150, 62, 450 * s, 272 * s); place($("f-tag"), (841 - 354 * s) / 2, 62 + 266 * s, 354 * s, 106 * s); place($("f-tagt"), (841 - 354 * s) / 2 + 354 * s * 0.18, 381 + 106 * s * 0.1, 354 * s * 0.64, 106 * s * 0.68);
      const card = (id, x, y, w, h, cx) => { place($(id), x, y, w * 1.18, h * 1.18); const e = $(id), k = u * 1.18, S = (v) => v * u;
        const av = e.querySelector(".mc-av"); av.style.cssText = `left:${S(cx * 1.18 - 95)}px;top:${S(190 * 1.18 - 95)}px;width:${S(190)}px;height:${S(190)}px`;
        const rb = e.querySelector(".mc-rb"); rb.style.cssText = `left:${S(cx * 1.18 - 146)}px;top:${S(290 * 1.18 - 28)}px;width:${S(292)}px;height:${S(54)}px`;
        const xp = e.querySelector(".mc-xp"); xp.style.cssText = `left:${S(cx * 1.18 - 120)}px;top:${S(337 * 1.18 - 30)}px;width:${S(240)}px;height:${S(40)}px`; };
      card("f-cl", 20, 541, 290, 384, 148); card("f-cr", 507, 534, 266, 392, 133);
      place($("f-vs"), 297, 664, 275 * 0.9, 252 * 0.9); place($("f-mas"), 157, 966, 479 * 1.1, 291 * 1.1);
      place($("f-plank"), 25, 1235, 790, 148);
      [["f-t1", 24, 225], ["f-t2", 296, 227], ["f-t3", 568, 229]].forEach(([id, x, w]) => place($(id), x, 1405, w * 1.1, 197 * 1.1));
  } else if (current === "search") {
    place($("s-sign"), 60, 190, 720, 365);
    place($("s-text"), 160, 308, 521, 184);
    place($("s-paper"), 215, 1110, 410, 305);
    place($("s-sub"), 70, 1480, 700, 130);
    if (kind === "quick") startSearch(ctx);
  }
}
/** Lays the scene out, then measures where its widgets end so the next pass can crop the decor below them. */
/** Text that must stay on one line inside its box (class "fitw"): shrinks until it fits, never below 55%, so a longer language never spills out. */
function fitAll() {
  const els = [...document.querySelectorAll(".screen.on .fitw, .screen.on .fith, .aw-ov .fitw, .aw-ov .fith, .pw-ov .fitw")];
  // all writes first, then all reads, then the shrinking of the few that overflow: one layout pass instead of one per element
  for (const e of els) e.style.fontSize = "";
  // the real width of the text against the real width of the box (scrollWidth is rounded, and Safari starts the "…" at a fraction of a pixel)
  const over = (e) => (e.classList.contains("fitw") && (e.scrollWidth > e.clientWidth + 1 || textWidth(e) > e.getBoundingClientRect().width + 0.01)) || (e.classList.contains("fith") && e.scrollHeight > e.clientHeight + 1);
  // the outline (-webkit-text-stroke) is painted half its width outside each edge of the letters, so the text really takes its width + the stroke
  const textWidth = (e) => { const r = document.createRange(); r.selectNodeContents(e); return r.getBoundingClientRect().width + (parseFloat(getComputedStyle(e).webkitTextStrokeWidth) || 0); };
  const todo = [];
  for (const e of els) if (e.clientWidth >= 4 && over(e)) todo.push([e, parseFloat(getComputedStyle(e).fontSize)]);
  for (const [e, base] of todo) { let k = 1; while (k > 0.55 && over(e)) { k -= 0.04; e.style.fontSize = base * k + "px"; } }
  // "fit2" (the app's LetteredText with maxLines = 2): one line while it fits at 80% or more of its size, otherwise two lines,
  // shrinking only if even two lines do not fit
  for (const e of document.querySelectorAll(".screen.on .fit2")) {
    e.style.fontSize = ""; e.style.whiteSpace = "nowrap";
    const base = parseFloat(getComputedStyle(e).fontSize), wide = () => textWidth(e) > e.getBoundingClientRect().width + 0.01;
    let k = 1; while (k > 0.8 && wide()) { k -= 0.04; e.style.fontSize = base * k + "px"; }
    if (!wide()) continue;
    e.style.whiteSpace = "normal"; e.style.fontSize = ""; k = 1;
    while (k > 0.55 && e.scrollHeight > e.clientHeight + 1) { k -= 0.04; e.style.fontSize = base * k + "px"; }
  }
}
function layout() {
  layoutOnce(); fitAll();
  if (current === "home") return;
  if (["guess", "result", "res2", "lvmap"].includes(current)) return;
  const st = stage.getBoundingClientRect(); if (!st.height || !u) return;
  const { w: vw, h: vh } = viewport();
  const have = safeRows[current], edge = (have ? have.b : ART_H) - 2;
  let fixed = 0, fill = false;
  for (const el of document.querySelectorAll("#" + current + " > :not(.bg):not(.wood)")) {
    const r = el.getBoundingClientRect(); if (!r.height || !r.width) continue;
    const b = (r.bottom - st.top) / u;
    if (b >= edge) { fill = true; continue; } // a list that runs to the bottom simply gets shorter
    fixed = Math.max(fixed, b);
  }
  // Fully across the width needs this many art rows on screen; lists can shrink to it, fixed widgets cannot.
  const fullB = SAFE_TOP + vh / (vw / ART_W);
  const want = Math.round(fill ? Math.max(fixed + SAFE_BELOW / 2, fullB) : fixed + (SAFE_BELOW_OF[current] ?? SAFE_BELOW));
  if (!fixed && !fill) return;
  // layoutOnce() draws the screen's content again (the store, for one), so the labels are fitted again after it
  if (want >= ART_H - 40) { if (have) { delete safeRows[current]; layoutOnce(); fitAll(); } return; }
  if (have && Math.abs(have.b - want) < 6) return;
  safeRows[current] = { t: SAFE_TOP, b: want };
  layoutOnce(); fitAll();
}
addEventListener("resize", layout);
// a font that finishes loading after the text was fitted makes it wider: fit again then
document.fonts?.addEventListener?.("loadingdone", () => fitAll());
window.visualViewport?.addEventListener("resize", layout);
// A soft keyboard may pan the visual viewport instead of shrinking the page: follow it, and keep the page itself from scrolling away.
window.visualViewport?.addEventListener("scroll", () => { window.scrollTo(0, 0); layout(); });
// only a text field raises the keyboard: tapping a plain button must not re-lay-out (and so reset) the scene
const isTyping = (e) => /^(INPUT|TEXTAREA|SELECT)$/.test(e.target?.tagName || "") || e.target?.isContentEditable;
// the scene is laid out again only when the window really moved (keyboard up or down): a no-change layout still makes Safari repaint the whole picture, which showed as a flash behind the typing window
const vpSig = () => { const v = viewport(); return [v.w, v.h, v.ox, v.oy, kbdH].join(); };
const relayoutIfMoved = () => { window.scrollTo(0, 0); if (vpSig() !== lastVp) layout(); };
document.addEventListener("focusin", (e) => { if (!isTyping(e)) return; for (const ms of [120, 350, 700]) setTimeout(relayoutIfMoved, ms); });
document.addEventListener("focusout", (e) => { if (!isTyping(e)) return; for (const ms of [120, 350]) setTimeout(relayoutIfMoved, ms); });

const SPK = '<svg viewBox="0 0 24 24"><path d="M3 9v6h4l5 5V4L7 9H3zm13.5 3A4.5 4.5 0 0 0 14 8v8a4.47 4.47 0 0 0 2.5-4zM14 3.2v2.1a7 7 0 0 1 0 13.4v2.1a9 9 0 0 0 0-17.6z"/></svg>';
function paintMusic() { for (const id of ["d-music", "g-music"]) { const b = $(id); b.innerHTML = SPK; b.classList.toggle("off", !(P.prefs.s0 && P.prefs.s1)); } }
for (const id of ["d-music", "g-music"]) $(id).onclick = () => { P.prefs.s1 = !P.prefs.s1; saveP(); paintMusic(); syncMusic(); };
// Pictures of screens that are not showing are only fetched when the screen first opens (the first load used to pull 3.7 MB).
// pictures that carry words exist once per language: Turkish keeps the plain name, pt / es get _pt / _es, anything else _en
const LOCAL_IMGS = /img\/(du_title|bg_worlds)\.webp$/;
const localImg = (u) => (LOCAL_IMGS.test(u) && lang !== "tr" ? u.replace(".webp", "_" + (lang === "pt" || lang === "es" ? lang : "en") + ".webp") : u);
function loadImgs(id) { const s = document.getElementById(id); if (!s) return; s.querySelectorAll("img[data-src]").forEach((i) => { i.src = localImg(i.dataset.src); i.removeAttribute("data-src"); }); }
let freshScreen = true;
// As in the app: the login-streak window opens once, after the first game finished in a visit (not when the page is opened), when the player is back on the home screen.
let gamePlayed = false;
function show(id) {
  freshScreen = true;
  if (id === "res2" || id === "result") gamePlayed = true;
  else if (id === "home" && gamePlayed) { gamePlayed = false; setTimeout(() => { if (current === "home") checkStreak(ctx); }, 600); }
  loadImgs(id);
  if (id === "home") paintXpEvent(ctx);
  current = id; if (typeof paintMusic === "function" && P.prefs) paintMusic();
  for (const s of document.querySelectorAll(".screen")) s.classList.toggle("on", s.id === id);
  paintBackdrop(id);
  layout(); freshScreen = false; paintTeamPill();
}
/** A thin gap beside the art is closed with a mirror of the scene's own edge, so vines and wood carry on seamlessly; wider gaps keep the soft backdrop. */
function paintEdges(W, H, gap, top) {
  const bgEl = document.querySelector("#" + current + " > img.bg");
  const src = bgEl && (bgEl.getAttribute("src") || bgEl.dataset.src);
  const slice = SIDE_SLICE[current] || 0, sw = slice * W, wide = WIDE[current];
  let sliced = false, wideOn = false;
  for (const side of ["l", "r"]) {
    const e = $("edge-" + side); if (!e) continue;
    const on = !!src && gap > 0.5 && gap <= W * 0.3;
    e.style.display = on ? "block" : "none";
    if (!on) continue;
    if (wide) {
      // one painting for the whole screen (the stage's own copy is hidden below), so there is no colour seam between middle and sides
      if (!wideReady.has(wide.src)) { wideReady.add(wide.src); const im = new Image(); im.onload = () => { wideReady.add(wide.src + "!"); layout(); }; im.src = wide.src; }
      if (!wideReady.has(wide.src + "!")) { e.style.display = "none"; continue; }
      const k = W / (wide.x1 - wide.x0), ew = Math.ceil((W + 2 * gap) / 2) + 1;
      e.style.transform = "none"; e.style.filter = "none";
      const bx = side === "l" ? gap - wide.x0 * k : ew - gap - wide.x1 * k;
      e.style.cssText += `;width:${ew}px;top:${top}px;height:${H}px;background-image:url("${wide.src}");background-size:${wide.w * k}px ${wide.h * k}px;background-position:${bx}px ${-wide.y0 * k}px;${side === "l" ? "left:0" : "right:0"}`;
      wideOn = true;
      continue;
    }
    if (slice) {
      // the outer slice of the scene is drawn here, stretched to also cover the gap; the stage's own copy of that slice is clipped away
      sliced = true;
      const ew = gap + sw + 1, bw = W * ew / (sw + 1);
      e.style.transform = "none"; e.style.filter = "none";
      e.style.cssText += `;width:${ew}px;top:${top}px;height:${H}px;background-image:url("${src}");background-size:${bw}px ${H}px;background-position:${side === "l" ? "0" : "100%"} top;${side === "l" ? "left:0" : "right:0"}`;
      continue;
    }
    const mirror = gap <= W * 0.16; // a mirror of the scenery edge, so vines and wood carry on seamlessly
    const bw = mirror ? W + 6 : W * (gap + 1) / 3;
    e.style.transform = mirror ? "scaleX(-1)" : "none";
    e.style.filter = mirror ? "none" : "blur(22px) brightness(.9)";
    const px = mirror ? (side === "l" ? "-3px" : "calc(100% + 3px)") : (side === "l" ? "0" : "100%");
    e.style.cssText += `;width:${gap + 1}px;top:${top}px;height:${H}px;background-image:url("${src}");background-size:${bw}px ${H}px;background-position:${px} top;${side === "l" ? "left:0" : "right:0"}`;
  }
  if (bgEl) bgEl.style.visibility = wideOn ? "hidden" : "";
  if (bgEl) bgEl.style.clipPath = sliced ? `inset(0 ${sw}px 0 ${sw}px)` : "";
  stage.style.background = sliced || wideOn ? "transparent" : "";
}
/** The art is a fixed tall shape; the strips beside it carry a soft, enlarged copy of the same scene instead of bare wood. */
function paintBackdrop(id) {
  const e = $("backdrop"); if (!e) return;
  const bg = document.querySelector("#" + id + " > img.bg");
  const src = bg && (bg.getAttribute("src") || bg.dataset.src);
  e.style.backgroundImage = src ? `url("${src}")` : "none";
}

// ---------- text ----------
const TITLE_TR = document.title;
function applyLang() {
  const x = t();
  document.documentElement.lang = lang; setLang(lang);
  document.title = lang === "tr" ? TITLE_TR : inLang({ en: "Karalak – Draw, remember, race!", pt: "Karalak – Desenhe, lembre, dispute!", es: "Karalak – ¡Dibuja, recuerda, compite!" });
  // the page's description in the language shown (the static one in index.html is Turkish, for the plain-HTML crawlers)
  document.querySelector('meta[name="description"]')?.setAttribute("content", inLang({
    tr: "Karalak: arkadaşlarınla çizim ve hafıza oyunu. Kelimeyi çiz, rakibinin çizimini hatırla, tahmin et ve ligde yüksel. Android'de Google Play'den indir, iPhone'da tarayıcıda oyna.",
    en: "Karalak: a drawing and memory game to play with friends. Draw the word, remember the drawings, guess and climb the league. Get it on Google Play for Android, or play in the browser on iPhone.",
    pt: "Karalak: um jogo de desenho e memória para jogar com amigos. Desenhe a palavra, lembre dos desenhos, adivinhe e suba na liga. Baixe na Google Play para Android ou jogue no navegador do iPhone.",
    es: "Karalak: un juego de dibujo y memoria para jugar con amigos. Dibuja la palabra, recuerda los dibujos, adivina y sube en la liga. Descárgalo en Google Play para Android o juega en el navegador del iPhone." }));
  $("d-next-t").textContent = x.next; $("g-ok-t").textContent = S("submit_guess");
  $("w-title").textContent = x.wTitle; $("w-body").textContent = x.wBody; $("w-go-t").textContent = x.wGo; $("w-skip").textContent = x.wSkip;
  $("s-text").textContent = x.searching; $("s-sub").textContent = x.searchSub; $("again-t").textContent = x.again;
  $("dlg-text").textContent = x.leave; $("dlg-yes").textContent = x.yes; $("dlg-no").textContent = x.no;
  $("g-input").placeholder = S("what_did_you_draw");
  try { localStorage.setItem("lang", lang); } catch {}
  refreshHome();
}

// ---------- drawing ----------
function fitCanvas(c) {
  const r = c.getBoundingClientRect(), d = window.devicePixelRatio || 1;
  c.width = Math.max(1, Math.round(r.width * d)); c.height = Math.max(1, Math.round(r.height * d));
}
// Strokes are lists of {x,y} in canvas pixels (the shape Android stores); every viewer fits them to the box.
function paint(canvas, strokes, live = false, pen = "CLASSIC", fitTo = null) {
  const ctx = canvas.getContext("2d"), w = canvas.width, h = canvas.height, d = window.devicePixelRatio || 1;
  ctx.clearRect(0, 0, w, h);
  const pts = (fitTo || strokes).flat();
  if (!pts.length) return;
  let sc = d, ox = 0, oy = 0;
  if (!live) {
    const xs = pts.map((p) => p.x), ys = pts.map((p) => p.y);
    const minX = Math.min(...xs), minY = Math.min(...ys);
    const cw = Math.max(1, Math.max(...xs) - minX), ch = Math.max(1, Math.max(...ys) - minY);
    const pad = Math.min(w, h) * 0.08;
    sc = Math.min((w - 2 * pad) / cw, (h - 2 * pad) / ch);
    ox = (w - cw * sc) / 2 - minX * sc; oy = (h - ch * sc) / 2 - minY * sc;
  }
  ctx.lineCap = ctx.lineJoin = "round";
  ctx.lineWidth = live ? 6 * d : Math.min(13.5 * d, Math.max(1.6 * d, 7 * sc));
  const pObj = (() => { try { return penById(pen); } catch { return null; } })();
  if (pObj && pObj.effect && pObj.effect !== "NONE") {
    // premium pen: every stroke goes through the effect painter, in device pixels
    let dist = 0; const w = live ? 6 * d : Math.min(13.5 * d, Math.max(1.6 * d, 7 * sc));
    for (const s of strokes) dist = drawFxStroke(ctx, s.map((p) => ({ x: p.x * sc + ox, y: p.y * sc + oy })), pObj, w, performance.now() / 1000, d, dist);
    return;
  }
  const cols = penColors(pen);
  let dist = 0;
  for (const s of strokes) {
    if (s.length === 1) { ctx.strokeStyle = colorAt(cols, dist); ctx.beginPath(); ctx.moveTo(s[0].x * sc + ox, s[0].y * sc + oy); ctx.lineTo(s[0].x * sc + ox + 0.1, s[0].y * sc + oy); ctx.stroke(); continue; }
    if (cols.length === 1) { ctx.strokeStyle = cols[0]; ctx.beginPath(); s.forEach((p, i) => (i ? ctx.lineTo(p.x * sc + ox, p.y * sc + oy) : ctx.moveTo(p.x * sc + ox, p.y * sc + oy))); ctx.stroke(); continue; }
    for (let i = 1; i < s.length; i++) {
      dist += Math.hypot(s[i].x - s[i - 1].x, s[i].y - s[i - 1].y);
      ctx.strokeStyle = colorAt(cols, dist); ctx.beginPath();
      ctx.moveTo(s[i - 1].x * sc + ox, s[i - 1].y * sc + oy); ctx.lineTo(s[i].x * sc + ox, s[i].y * sc + oy); ctx.stroke();
    }
  }
}
function penColors(id) { try { const p = penById(id); return p.colors.length ? p.colors : ["#2E2A26"]; } catch { return ["#2E2A26"]; } }
function colorAt(cols, dist) {
  if (cols.length === 1) return cols[0];
  const t = ((dist / 420) % 1 + 1) % 1 * cols.length, i = Math.floor(t) % cols.length, f = t - Math.floor(t), a = cols[i], b = cols[(i + 1) % cols.length];
  const h = (x) => [1, 3, 5].map((k) => parseInt(x.slice(k, k + 2), 16));
  const [r1, g1, b1] = h(a), [r2, g2, b2] = h(b);
  return `rgb(${Math.round(r1 + (r2 - r1) * f)},${Math.round(g1 + (g2 - g1) * f)},${Math.round(b1 + (b2 - b1) * f)})`;
}
// A premium pen keeps moving, so the canvas it is drawn on is redrawn every frame while visible.
function fxLoop() {
  const pObj = (() => { try { return penById(P.pen); } catch { return null; } })();
  const animated = pObj && pObj.effect && pObj.effect !== "NONE";
  // Only a premium pen on the drawing / guessing screens needs a frame loop; everywhere else just look again in half a second.
  if (animated && (current === "guess" || current === "draw")) { current === "guess" ? paintGuess() : paintLive(); requestAnimationFrame(fxLoop); } else setTimeout(fxLoop, 500);
}
fxLoop();
const paintLive = () => { liveDrawn = null; return current === "draw" && round[idx] && paint($("pad"), round[idx].strokes, true, P.pen); };
// While a finger draws, the pad is painted at most once a frame, and a plain pen only adds the new piece of the line instead of
// redrawing every stroke on every move (that grew slower with each stroke and stuttered on iPhones). `liveDrawn` remembers how much
// of which stroke is already on the canvas and the ink distance a rainbow pen had reached there.
let liveDrawn = null, liveFrame = 0;
function paintLiveSoon() { if (!liveFrame) liveFrame = requestAnimationFrame(() => { liveFrame = 0; paintLiveAdd(); }); }
function paintLiveAdd() {
  const w = current === "draw" && round[idx]; if (!w) return;
  const s = w.strokes[w.strokes.length - 1], pObj = (() => { try { return penById(P.pen); } catch { return null; } })();
  if (!s || (pObj && pObj.effect && pObj.effect !== "NONE")) return paintLive(); // a moving pen is redrawn whole by fxLoop anyway
  if (!liveDrawn || liveDrawn.s !== s || liveDrawn.n > s.length) {
    paintLive(); // the whole drawing once, then only what this stroke adds
    let dist = 0; for (const q of w.strokes) if (q !== s && q.length > 1) for (let i = 1; i < q.length; i++) dist += Math.hypot(q[i].x - q[i - 1].x, q[i].y - q[i - 1].y);
    for (let i = 1; i < s.length; i++) dist += Math.hypot(s[i].x - s[i - 1].x, s[i].y - s[i - 1].y);
    liveDrawn = { s, n: s.length, dist }; return;
  }
  if (liveDrawn.n === s.length) return;
  const c = $("pad"), ctx = c.getContext("2d"), d = window.devicePixelRatio || 1, cols = penColors(P.pen);
  ctx.lineCap = ctx.lineJoin = "round"; ctx.lineWidth = 6 * d;
  let dist = liveDrawn.dist;
  if (cols.length === 1) {
    ctx.strokeStyle = cols[0]; ctx.beginPath(); ctx.moveTo(s[liveDrawn.n - 1].x * d, s[liveDrawn.n - 1].y * d);
    for (let i = liveDrawn.n; i < s.length; i++) ctx.lineTo(s[i].x * d, s[i].y * d);
    ctx.stroke();
  } else for (let i = liveDrawn.n; i < s.length; i++) {
    dist += Math.hypot(s[i].x - s[i - 1].x, s[i].y - s[i - 1].y);
    ctx.strokeStyle = colorAt(cols, dist); ctx.beginPath(); ctx.moveTo(s[i - 1].x * d, s[i - 1].y * d); ctx.lineTo(s[i].x * d, s[i].y * d); ctx.stroke();
  }
  liveDrawn.n = s.length; liveDrawn.dist = dist;
}
const paintGuess = () => current === "guess" && gOrder.length && gw() && (paint($("view"), gw().strokes, false, P.pen), fadeGuessDog(gw().strokes));
// The pup's head is drawn above the paper, so a line that runs behind it is hidden and looks untidy: while the drawing on screen runs
// through the head, the head steps back (a ghost); a drawing that keeps clear of it leaves it in full colour (as in the app).
let dogKey = "", dogStrokes = null;
function fadeGuessDog(strokes) {
  const dog = $("g-dog"), cv = $("view"); if (!dog || !cv) return;
  const c = cv.getBoundingClientRect(), r = dog.getBoundingClientRect(), key = `${strokes.length}:${strokes[0] && strokes[0].length}:${Math.round(c.width)}x${Math.round(c.height)}:${Math.round(r.left)},${Math.round(r.top)}`;
  if (key === dogKey && strokes === dogStrokes) return;
  dogKey = key; dogStrokes = strokes;
  const pts = strokes.flat(); let hit = false;
  if (pts.length && c.width && c.height) {
    const xs = pts.map((p) => p.x), ys = pts.map((p) => p.y), minX = Math.min(...xs), minY = Math.min(...ys), cw = Math.max(1, Math.max(...xs) - minX), ch = Math.max(1, Math.max(...ys) - minY);
    const pad = Math.min(c.width, c.height) * 0.08, sc = Math.min((c.width - 2 * pad) / cw, (c.height - 2 * pad) / ch), ox = (c.width - cw * sc) / 2 - minX * sc, oy = (c.height - ch * sc) / 2 - minY * sc, m = 8;
    const L = r.left - c.left - m, T = r.top - c.top - m, R = r.right - c.left + m, B = r.bottom - c.top + m;
    const inside = (x, y) => x >= L && x <= R && y >= T && y <= B;
    outer: for (const st of strokes) for (let i = 0; i < st.length; i++) {
      const x = st[i].x * sc + ox, y = st[i].y * sc + oy;
      if (inside(x, y)) { hit = true; break outer; }
      if (i) { const px = st[i - 1].x * sc + ox, py = st[i - 1].y * sc + oy, n = Math.ceil(Math.hypot(x - px, y - py) / 6); for (let k = 1; k < n; k++) if (inside(px + ((x - px) * k) / n, py + ((y - py) * k) / n)) { hit = true; break outer; } }
    }
  }
  dog.style.transition = "opacity .35s"; dog.style.opacity = hit ? "0.14" : "1";
}

(() => {
  const c = $("pad"); let cur = null;
  // the pad's place is read once per stroke, not on every move (each read can force a layout in the middle of a line)
  let box = null;
  const pt = (e) => { const r = box || c.getBoundingClientRect(); return { x: Math.round(e.clientX - r.left), y: Math.round(e.clientY - r.top) }; };
  const erase = (p) => {
    const w = round[idx]; let best = -1, bd = 26;
    w.strokes.forEach((s, i) => s.forEach((q) => { const d = Math.hypot(q.x - p.x, q.y - p.y); if (d < bd) { bd = d; best = i; } }));
    if (best >= 0) { w.strokes.splice(best, 1); paintLive(); refreshTools(); }
  };
  c.addEventListener("pointerdown", (e) => {
    c.setPointerCapture(e.pointerId); box = c.getBoundingClientRect();
    if (tool === "erase") { cur = "erase"; erase(pt(e)); return; }
    cur = [pt(e)]; round[idx].strokes.push(cur); paintLiveSoon();
  });
  c.addEventListener("pointermove", (e) => {
    if (!cur) return;
    if (cur === "erase") return erase(pt(e));
    cur.push(pt(e)); paintLiveSoon();
  });
  const end = () => { if (cur && cur !== "erase") paintLiveAdd(); cur = null; box = null; refreshTools(); };
  c.addEventListener("pointerup", end); c.addEventListener("pointercancel", end);
})();
function refreshTools() {
  const has = round[idx]?.strokes.length > 0;
  $("t-undo").disabled = !has; $("t-clear").disabled = !has;
  $("t-pen").classList.toggle("on", tool === "pen"); $("t-erase").classList.toggle("on", tool === "erase");
}
$("t-pen").onclick = () => { tool = "pen"; refreshTools(); };
$("t-erase").onclick = () => { tool = "erase"; refreshTools(); };
$("t-undo").onclick = () => { round[idx].strokes.pop(); paintLive(); refreshTools(); };
$("t-clear").onclick = () => { round[idx].strokes = []; paintLive(); refreshTools(); };

// ---------- flow ----------
function setRing(ring, arc, timeEl, left, total) {
  timeEl.textContent = left;
  arc.style.strokeDashoffset = 276.5 * (1 - Math.max(0, left) / total);
  ring.classList.toggle("warn", left <= 3);
}
let levelRun = null, kind = "quick", relaxed = false;
async function ensureWords() { if (words.lang !== lang) { words = await (await fetch(t().file)).json(); words.lang = lang; } }
// What a new round may deal (WordDao's draws): approved, and under three words — three-word phrases are too slow to type.
// Rounds someone else already started (online rooms, duels, quick match opponents) still look ids up in the full list.
const dealable = () => words.filter((w) => w.approved !== false && String(w.text).trim().split(/\s+/).length < 3);
function pickRoomWords(r) {
  const diffs = r.difficulty ? r.difficulty.split(",") : ["EASY", "MEDIUM", "HARD"], cats = r.category ? r.category.split(",") : null;
  return dealable().filter((w) => diffs.includes(w.difficulty) && (!cats || cats.includes(w.category))).sort(() => Math.random() - 0.5).slice(0, r.wordCount || 10).map((w) => w.id);
}
let teamInfo = null;
function paintTeamPill() {
  let e = document.getElementById("team-pill");
  if (!e) { e = document.createElement("div"); e.id = "team-pill"; document.getElementById("stage").append(e); }
  const on = teamInfo && kind === "online" && (current === "draw" || current === "guess");
  e.style.display = on ? "" : "none";
  if (on) e.textContent = `${chatText("online_team_yours", lang, teamInfo.teamId)} · ${teamInfo.mate ? chatText("online_team_mate", lang, teamInfo.mate) : chatText("online_team_mate_missing", lang)}`;
}
async function startOnlineGame(r) {
  teamInfo = null;
  if (r.teamMode) { await loadChat(); const uid = await net.myUid(), mine = (r.players || {})[uid]; if (mine && mine.teamId) { const mate = Object.entries(r.players).find(([u, p]) => u !== uid && p.teamId === mine.teamId && !p.left); teamInfo = { teamId: mine.teamId, mate: mate ? mate[1].displayName : null }; } }
  await ensureWords(); kind = "online"; levelRun = null; relaxed = r.mode === "RELAXED";
  const byId = new Map(words.map((w) => [w.id, w]));
  begin((r.wordIds || []).map((id) => byId.get(id)).filter(Boolean));
}
async function startLevel(w, l) {
  levelRun = { w, l }; kind = "level"; relaxed = false;
  const mix = mixFor(w, l);
  if (words.lang !== lang) { words = await (await fetch(t().file)).json(); words.lang = lang; }
  const picks = [];
  for (const [d, n] of Object.entries(mix)) picks.push(...dealable().filter((x) => x.difficulty === d).sort(() => Math.random() - 0.5).slice(0, n));
  begin(picks.sort(() => Math.random() - 0.5));
}
// The tutorial's three words are the app's own (tutorial_word_1..3 in strings.json), so a change there reaches the web too.
const tutWords = () => [1, 2, 3].map((i) => S(`tutorial_word_${i}`));
// TutorialViewModel.kt, ported: word 1 untimed, word 2 on a 12 s clock, word 3 on 10 s; guesses on 10 s with the two jokers taught one by one
// (the clock stands still until the joker is used); coaching cards between the turns; practice jokers that never touch the real stock.
const TUT = { drawSeconds: [0, 9, 7], guessSeconds: 10, stockStart: 3 };
let tutStock = { FIRST_LETTER: 3, LETTER_COUNT: 3 }, tutSeen = {}, tutSpot = null;
const jokerN = (k) => (kind === "tutorial" ? tutStock[k] || 0 : P.jokers[k] || 0);
const jokerSpend = (k) => { if (kind === "tutorial") tutStock[k]--; else { P.jokers[k]--; saveP(); } };
/** The opening card keeps the welcome scene; [cont] runs on its button. */
function introCard(cont) {
  $("w-title").textContent = S("tutorial_intro_title"); $("w-body").textContent = S("tutorial_intro_body"); $("w-go-t").textContent = S("tutorial_intro_button");
  $("w-skip").style.display = ""; $("w-skip").textContent = S("tutorial_skip"); $("w-body").style.fontSize = "";
  const bg = document.querySelector("#welcome > img.bg"); bg.dataset.src = "img/bg_tutorial_welcome.webp"; bg.src = "img/bg_tutorial_welcome.webp";
  show("welcome"); $("w-go").onclick = cont;
}
/** Every later card is a window over the screen the player is on (dimmed behind it), not a different scene. [cont] runs on its button. */
function coachCard(title, body, button, cont) {
  const sp = $("tut-spot"); document.activeElement?.blur?.();
  $("tut-t").textContent = S(title); $("tut-b").textContent = S(body); $("tut-go-t").textContent = S(button);
  $("tut-card").style.cssText = ""; const bl = S(body).length; $("tut-card").className = bl <= 90 ? "f-short" : bl <= 190 ? "f-mid" : "f-long"; sp.classList.add("on", "coach"); $("tut-go").style.display = "";
  $("tut-go").onclick = () => { sp.classList.remove("on", "coach"); $("tut-go").style.display = "none"; cont(); };
}
function playTutorial() { introCard(startTutorial); $("w-skip").onclick = () => show("home"); }
async function startTutorial() {
  tutStock = { FIRST_LETTER: TUT.stockStart, LETTER_COUNT: TUT.stockStart }; tutSeen = {}; tutSpot = null;
  await ensureWords(); kind = "tutorial"; levelRun = null; relaxed = false;
  const byText = new Map(words.map((w) => [w.text.toLowerCase(), w]));
  const picked = tutWords().map((s, i) => byText.get(s.toLowerCase()) || { id: 900000 + i, text: s, difficulty: "EASY" });
  begin(picked);
}
// LeagueScorePublisher: this month's score onto the public profile — never for a player who may be under 13 (agegate.js).
function publishLeague() {
  if (childMode()) return;
  if (!P.leagueBanned) net.publishScore({ nickname: P.nick, periodXp: P.periodXp, periodId: periodId(), level: levelFor(P.xp), frameId: P.frame, totalXp: P.xp }).catch(() => {});
}
function endTutorial() { const first = !P.tutorialDone; P.tutorialDone = true; if (first) for (const k of ["FIRST_LETTER", "LETTER_COUNT", "EXTRA_TIME"]) P.jokers[k] = (P.jokers[k] || 0) + 3; saveP(); refreshHome(); show("home"); if (legalNeeded()) openAgeGate(stage); }
async function startDaily() {
  if (dailyState(P).done) return;
  await ensureWords(); kind = "daily"; levelRun = null; relaxed = false;
  begin(dailyWords(dealable(), todayEpoch(), lang));
}
let quickOpp = null, quickItems = [], quickItemsP = null;
/** Hızlı Eşleş's opponent, as in the app (GhostRunRepositoryImpl.findOpponent with BOT_OPPONENT_SHARE = 1): a round built from the
 *  hand-trained drawing set, so the words the web player draws are the ones the review queue wants; the live pool is only the fallback. */
async function pickOpponent() {
  try {
    const ids = await net.trainedWordIds(), have = new Set(dealable().map((w) => w.id));
    const g = makeGhostRun({ trainedIds: ids, hasWord: (id) => have.has(id), language: lang, level: levelFor(P.xp), points: POINTS, speedBonus: SPEED_BONUS, frameFor: highestFrameFor });
    // what the opponent can be is said once, on the search screen (quick_match_opponent_note), not on each card
    if (g) return g;
  } catch {}
  return net.findOpponent(lang, levelFor(P.xp));
}
// SearchingScene.kt texts: the sign reads "Rakip / aranıyor…" with its dots ticking, the plate says what is going on.
function paintSearching() {
  $("s-back").hidden = false;
  $("s-text").innerHTML = `<span>${S("quick_match_searching_title")}</span><span>${S("quick_match_searching_title2").replace(/[….s]+$/, "")}<span id="s-dots"><i>.</i><i>.</i><i>.</i></span></span>`;
  $("s-sub").replaceChildren(Object.assign(document.createElement("b"), { textContent: S("quick_match_searching_sub") }), Object.assign(document.createElement("small"), { textContent: S(childMode() ? "quick_match_opponent_note_child" : "quick_match_opponent_note") }));
}
async function startQuick() {
  levelRun = null; kind = "quick"; relaxed = false; quickOpp = null; quickItems = []; quickItemsP = null;
  const run = ++quickRun; searchCancelled = false;
  await ensureWords(); await loadGhostNames().catch(() => {}); paintSearching(); show("search");
  const minWait = new Promise((r) => setTimeout(r, 2000 + Math.random() * 3000));
  let failed = false;
  try { quickOpp = await Promise.race([pickOpponent(), new Promise((_, rej) => setTimeout(() => rej(new Error("timeout")), 10000))]); } catch { failed = true; }
  await minWait;
  if (current !== "search" || run !== quickRun || searchCancelled) return;
  const byId = new Map(words.map((w) => [w.id, w]));
  const picked = quickOpp ? (quickOpp.wordIds || []).map((id) => byId.get(id)).filter(Boolean) : [];
  if (!quickOpp || picked.length < 10) { quickOpp = null; quickMessage(failed || navigator.onLine === false ? "failed" : "empty"); return; }
  // a synthesized opponent's drawings carry no pen: they get the one a player of their level would draw with (ghost.js ghostPenFor)
  const gp = parseGhostId(quickOpp.id), botPen = gp ? ghostPenFor(gp.seed, quickOpp.level || 1) : null;
  quickItemsP = net.loadItems(quickOpp.id, new Map(words.map((w) => [w.id, w.text])), POINTS, SPEED_BONUS)
    .then((it) => (quickItems = botPen ? it.map((x) => (x.penSkin ? x : { ...x, penSkin: botPen })) : it)).catch(() => quickItems);
  showFound(quickOpp, () => begin(picked));
}
let quickRun = 0, searchCancelled = false;
/** Backing out while the search runs (QuickMatchScreen `leave`): the search stops at once, the sign says it is being cancelled, the screen closes after a moment. */
function cancelSearch() {
  if (searchCancelled || current !== "search" || kind !== "quick") return;
  searchCancelled = true; quickRun++;
  $("s-text").innerHTML = `<span>${S("quick_match_cancelling_title")}</span><span>${S("quick_match_cancelling_title2").replace(/[….s]+$/, "")}<span id="s-dots"><i>.</i><i>.</i><i>.</i></span></span>`;
  $("s-sub").replaceChildren(Object.assign(document.createElement("b"), { textContent: S("quick_match_cancelling_sub") }));
  setTimeout(() => { if (current === "search") show("home"); }, 1500);
}
/** The pool is empty / the opponent could not be fetched: a message on the wood with "Tekrar Ara" (QuickMatchState.Empty / Failed). */
function quickMessage(which) {
  $("qm-t").textContent = S("quick_match_" + which + "_title"); $("qm-b").textContent = S("quick_match_" + which + "_body"); $("qm-go").firstChild.textContent = S("quick_match_search_again");
  show("qmsg");
}
$("s-back").onclick = cancelSearch; $("qm-back").onclick = () => show("home"); $("qm-go").onclick = () => startQuick();
function msgNoOpp() { show("home"); msg(t().noOpp + inLang({ tr: ". Bir süre sonra tekrar dene ya da çevrimdışı oyna.", en: ". Try again in a bit or play offline.", pt: ". Tente de novo daqui a pouco ou jogue offline.", es: ". Inténtalo en un rato o juega sin conexión." })); }
// Countdowns run on a DEADLINE, as in the app (util/Countdown.kt): the clock keeps running while the tab is hidden or the phone is
// locked, and what is left is read off the clock, never counted in ticks. A countdown that ended AWAY_MS or more late hands that
// time to the next one (a word that timed out 30 s ago does not give the next word a fresh 20 s).
const AWAY_MS = 2000;
let carryMs = 0;
const secondsLeft = (ms) => (ms <= 0 ? 0 : Math.ceil(ms / 1000));
const takeStartMs = (seconds) => { const ms = seconds * 1000 - carryMs; carryMs = 0; return ms; };
function runDeadline(startMs, onSecond, onDone) {
  let end = performance.now() + startMs, shown = Infinity, timer = 0, dead = false;
  const step = () => {
    if (dead) return;
    const ms = end - performance.now();
    if (ms <= 0) { dead = true; const late = -ms; carryMs = late >= AWAY_MS ? late : 0; onDone(); return; }
    const left = secondsLeft(ms);
    if (left !== shown) { shown = left; onSecond(left); }
    timer = setTimeout(step, Math.min(1000, Math.max(20, ((ms - 1) % 1000) + 1)));
  };
  if (startMs <= 0) timer = setTimeout(step, 0); else step(); // already used up while away: finish after the caller has stored the handle
  return { stop() { dead = true; clearTimeout(timer); }, extend(ms) { end += ms; }, left() { return secondsLeft(end - performance.now()); } };
}
let foundTimer = null;
function showFound(opp, go) {
  const x = t(); show("found"); $("f-title").src = lang === "tr" ? "img/mf_title.webp" : "img/mf_title_" + (lang === "pt" || lang === "es" ? lang : "en") + ".webp";
  $("f-tagt").textContent = x.found; $("f-tagt").style.whiteSpace = "pre-line";
  $("f-t1").querySelector("span").textContent = x.tip1(10); $("f-t2").querySelector("span").textContent = x.tip2; $("f-t3").querySelector("span").textContent = x.tip3;
  fitAll(); // the tips are written after show() laid the screen out; on a small phone the longest runs past its note otherwise
  const card = (id, nick, lvl, frame, xp) => {
    const e = $(id); e.querySelector(".mc-rb span").textContent = nick; e.querySelector(".mc-xp b").textContent = fmtNum(xp) + " XP";
    const fr = frameRing(frameById(frame)); fr.style.cssText += ";width:100%;height:100%"; const av = e.querySelector(".mc-av"); av.replaceChildren(fr); av.append(Object.assign(document.createElement("b"), { className: "mc-lv", textContent: lvl }));
    e.classList.add(id === "f-cl" ? "in-l" : "in-r"); setTimeout(() => e.classList.remove("in-l", "in-r"), 60);
  };
  const myLv = levelFor(P.xp);
  card("f-cl", P.nick, myLv, P.frame, P.xp); card("f-cr", opp.nickname || "?", opp.level || 1, highestFrameFor(opp.level || 1), xpFor(opp.level || 1));
  $("f-vs").classList.remove("pop"); setTimeout(() => $("f-vs").classList.add("pop"), 350);
  const fill = $("f-fill"); fill.style.transition = "none"; fill.style.width = "3%"; void fill.offsetWidth; fill.style.transition = ""; fill.style.width = "100%";
  if (foundTimer) foundTimer.stop();
  foundTimer = runDeadline(5000, (left) => { $("f-pt").textContent = x.startIn(left); }, () => { if (current === "found") go(); });
}
function highestFrameFor(lv) { try { const L = frameListSafe().filter((f) => f.level > 0 && !f.league && f.level <= lv); return (L.pop() || { id: "SCRIBBLER" }).id; } catch { return "SCRIBBLER"; } }
async function start(k = "quick") {
  if (k === "quick") { if (!(await lockGate(ctx, () => start("quick")))) return; return startQuick(); }
  levelRun = null; kind = k; relaxed = false;
  await ensureWords();
  begin(dealable().sort(() => Math.random() - 0.5).slice(0, WORD_COUNT));
}
// Play Offline with the options chosen on the setup screen (WordCountScreen -> GameViewModel): the pool is cut by category and
// difficulty, shuffled, and the first N words are played; Untimed draws without the countdown.
async function startOffline({ count, relaxed: rx, cats, diffs }) {
  levelRun = null; kind = "offline"; relaxed = !!rx;
  await ensureWords();
  const all = dealable(), pool = all.filter((w) => (!cats.length || cats.includes(w.category)) && (!diffs.length || diffs.includes(w.difficulty)));
  begin([...(pool.length ? pool : all)].sort(() => Math.random() - 0.5).slice(0, count));
}
// Duels (GameViewModel's duel args): "new" plays a random mix that becomes a challenge for a friend; "play" asks the same words a friend drew.
let duelRun = null;
async function startDuel(run, count = 10) {
  levelRun = null; kind = "duel"; relaxed = false; duelRun = run; quickOpp = null;
  await ensureWords();
  if (run.mode === "play") {
    const picked = run.duel.wordIds.map((id) => words.find((w) => w.id === id)).filter(Boolean);
    if (!picked.length) { ctx.confirm(S("duel_not_found"), S("close"), () => {}); $("dlg-no").style.display = "none"; return; }
    return begin(picked);
  }
  begin(dealable().sort(() => Math.random() - 0.5).slice(0, count));
}
// The XP rate of the round, fixed when it starts so every word pays the same: a running XP event times the first Quick Match
// of the day (2x), as in GameViewModel.effectiveXpMultiplier.
let xpMult = 1, qmBonus = false, xpEventOnly = 1;
async function begin(picked) {
  // the XP event is a nice-to-have: a slow or blocked network (or a browser that will not start Firebase) must never keep a game from starting
  xpEventOnly = await Promise.race([net.xpEventMultiplier().catch(() => 1), new Promise((r) => setTimeout(() => r(1), 1500))]);
  qmBonus = kind === "quick" && !!quickOpp && P.qmDay !== todayEpoch();
  xpMult = xpEventOnly * (qmBonus ? eco.QUICK_MATCH_DAILY_BONUS_MULTIPLIER : 1);
  round = picked.map((w) => ({ ...w, strokes: [], guess: "", correct: false, points: 0, ms: 0, xp: 0 }));
  idx = 0; tool = "pen"; score = 0; nextDraw();
}
function nextDraw() {
  if (dTimer) dTimer.stop();
  if (idx >= round.length) {
    idx = 0; answered = 0; locked = false; gOrder = kind === "tutorial" ? round.map((_, i) => i) : shuffledIdx(round.length);
    if (kind === "tutorial") return coachCard("tutorial_guess_title", "tutorial_guess_body", "tutorial_generic_button", nextGuess);
    return startBreak(ctx, nextGuess);
  }
  if (kind === "tutorial" && idx > 0 && !tutSeen["d" + idx]) {
    tutSeen["d" + idx] = true;
    return idx === 1 ? coachCard("tutorial_timed_title", "tutorial_timed_body", "tutorial_generic_button", nextDraw)
      : coachCard("tutorial_last_word_title", "tutorial_last_word_body", "tutorial_generic_button", nextDraw);
  }
  const w = round[idx];
  const tut = kind === "tutorial", untimed = tut && idx === 0;
  // "Sonraki Kelime" shows only without a clock and in the tutorial (DrawingScreen: nextWordButton ?: isUntimed); on the tutorial's
  // last word it reads "Çizimi Bitir". In Turkish it is the painted button with the words in the picture, as tall as the tools.
  const nx = $("d-next"), last = tut && idx === round.length - 1;
  nx.style.display = relaxed || tut ? "" : "none";
  nx.classList.toggle("art", lang === "tr"); nx.classList.toggle("last", last);
  $("d-next-t").textContent = S(last ? "finish_drawing" : "next_word"); nx.setAttribute("aria-label", $("d-next-t").textContent);
  show("draw");
  $("d-ring").style.visibility = untimed ? "hidden" : "";
  // Normal mode shows the time left for the whole drawing phase beside the word number (the stopwatch pill of the app).
  const SW = '<svg class="sw" viewBox="0 0 24 24"><circle cx="12" cy="13.5" r="8" fill="#e8650f"/><path d="M12 8.5v5l3 2" stroke="#fff" stroke-width="2" fill="none" stroke-linecap="round"/><rect x="9" y="2" width="6" height="2.6" rx="1" fill="#e8650f"/></svg>';
  const restAfter = () => round.slice(idx + 1).reduce((s, q) => s + (DRAW_SECONDS[q.difficulty] ?? 7), 0);
  const paintProg = (left) => { $("d-prog").innerHTML = relaxed || tut ? `${idx + 1} / ${round.length}` : `${SW}${Math.floor((left + restAfter()) / 60)}:${String((left + restAfter()) % 60).padStart(2, "0")} · ${idx + 1}/${round.length}`; };
  $("d-word").style.animation = "none"; void $("d-word").offsetWidth; $("d-word").style.animation = "";
  $("d-word").textContent = w.text.charAt(0).toLocaleUpperCase(lang) + w.text.slice(1);
  const wl = w.text.length; $("d-word").style.fontSize = Math.max(40, Math.min(70, 425 * 0.97 / (wl * 0.5))) * u + "px";
  $("d-line").style.animation = "none"; void $("d-line").offsetWidth; $("d-line").style.animation = "";
  let total = tut ? TUT.drawSeconds[idx] : (DRAW_SECONDS[w.difficulty] ?? 7); const startMs = relaxed || untimed ? 0 : takeStartMs(total); let left = Math.min(total, secondsLeft(startMs)), usedTime = false;
  const arc = $("d-arc"); arc.style.transition = "none"; setRing($("d-ring"), arc, $("d-time"), left, total); void arc.getBoundingClientRect(); arc.style.transition = "";
  paintProg(left);
  tool = "pen"; refreshTools(); paintLive();
  const tj = $("d-timej"), refreshTj = () => { const n = P.jokers.EXTRA_TIME || 0; $("d-timej-n").textContent = n; $("d-timej-t").textContent = S("drawing_time_joker"); tj.classList.toggle("dis", usedTime || n <= 0); tj.style.display = relaxed || tut ? "none" : ""; };
  refreshTj();
  tj.onclick = () => { if (usedTime || (P.jokers.EXTRA_TIME || 0) <= 0) return; usedTime = true; P.jokers.EXTRA_TIME--; saveP(); if (dTimer) dTimer.extend(10000); left += 10; total += 10; setRing($("d-ring"), arc, $("d-time"), left, total); sfx.buy(); sparkFlight(tj, $("d-ring"), "+10"); refreshTj(); };
  if (!relaxed && !untimed) dTimer = runDeadline(startMs, (l) => {
    left = l; setRing($("d-ring"), arc, $("d-time"), left, total); paintProg(left);
    if (left > 0 && left <= 3) sfx.tick();
  }, () => { left = 0; setRing($("d-ring"), arc, $("d-time"), 0, total); paintProg(0); finishDraw(); });
}
/** The pill (252 x 70, words on it) or, in Turkish, the painted button (800:287, right end at 800, top and height of the tools). */
function placeNext() { const art = $("d-next").classList.contains("art"), h = 98, w = h * 800 / 287; art ? place($("d-next"), 800 - w, 1433, w, h) : place($("d-next"), 540, 1452, 252, 70); }
function finishDraw() { if (dTimer) dTimer.stop(); idx++; nextDraw(); }
$("d-next").onclick = finishDraw;

// The guess order is shuffled after the drawing (GameViewModel.startGuessPhase): `idx` is a position in gOrder, the drawings stay in
// the order they were made. A skipped word goes to the end of the queue with the seconds it still had.
let gOrder = [], answered = 0, locked = false, gLeft = 0;
const gw = () => round[gOrder[idx]];
const shuffledIdx = (n) => { const a = Array.from({ length: n }, (_, i) => i); for (let i = n - 1; i > 0; i--) { const j = Math.floor(Math.random() * (i + 1)); [a[i], a[j]] = [a[j], a[i]]; } return a; };
let jk = { first: false, count: false };
function renderHint(w) {
  const box = $("g-blanks"); box.replaceChildren();
  const groups = w.text.split(" ").map((g) => [...g].filter((ch) => /\p{L}|\d/u.test(ch)));
  if (jk.count) {
    groups.forEach((g, gi) => { const e = document.createElement("div"); e.className = "grp"; g.forEach((ch, ci) => { const s = document.createElement("div"); s.className = "ch"; s.textContent = jk.first && gi === 0 && ci === 0 ? ch.toLocaleUpperCase(lang) : ""; e.append(s); }); box.append(e);
      // a word longer than the row shrinks its blanks to fit instead of running out of the drawing area
      const room = box.clientWidth - 40 * u, need = (g.length * 54 - 8) * u; if (room > 0 && need > room) e.style.setProperty("--k", Math.max(0.45, room / need).toFixed(3));
    });
  } else if (jk.first) {
    const e = document.createElement("div"); e.className = "txt ink"; e.style.cssText = "font-size:calc(var(--u)*40);background:#ffe9b0;border-radius:99px;padding:0 calc(var(--u)*26);height:calc(var(--u)*64)"; e.textContent = S("hint_first_letter", groups[0][0].toLocaleUpperCase(lang)); box.append(e);
  }
}
/** "n/N Doğru tahmin": updated the moment an answer is judged, so the last right word shows 3/3 before the lesson or round ends. */
function paintRight() { $("jt-ad").innerHTML = `<b>${round.filter((q) => q.correct).length}/${round.length}</b><span>${S("result_stat_correct")}</span>`; }
function refreshJokers(w) {
  const f = jokerN("FIRST_LETTER"), c = jokerN("LETTER_COUNT"), x = t(), tut = kind === "tutorial";
  // The first tile (the app's rewarded-ad "hint") has no job on the web, and a hint would be unfair to the app's players: it only shows
  // how many words were guessed right so far.
  const ad = $("jt-ad");
  ad.classList.remove("dis"); ad.disabled = true; ad.classList.add("info"); paintRight();
  $("jt-first").querySelector("span").textContent = S("joker_first_letter_short"); $("jt-first").querySelector("i").textContent = f; $("jt-first").classList.toggle("dis", jk.first || f <= 0);
  $("jt-count").querySelector("span").textContent = S("joker_letter_count_short"); $("jt-count").querySelector("i").textContent = c; $("jt-count").classList.toggle("dis", jk.count || c <= 0);
  $("jt-skip").querySelector("span").textContent = S("skip_guess"); $("jt-skip").classList.toggle("dis", tut || !!w.skipped || idx >= gOrder.length - 1);
}
$("jt-first").onclick = () => { const w = gw(); if (locked || !w) return; if (jk.first || jokerN("FIRST_LETTER") <= 0 || (tutSpot && tutSpot.joker !== "FIRST_LETTER")) return; jk.first = true; jokerSpend("FIRST_LETTER"); sfx.buy(); renderHint(w); refreshJokers(w); endSpot(); };
$("jt-count").onclick = () => { const w = gw(); if (locked || !w) return; if (jk.count || jokerN("LETTER_COUNT") <= 0 || (tutSpot && tutSpot.joker !== "LETTER_COUNT")) return; jk.count = true; jokerSpend("LETTER_COUNT"); sfx.buy(); renderHint(w); refreshJokers(w); endSpot(); };
$("jt-skip").onclick = () => {
  const w = gw(); if (!w || locked || tutSpot || kind === "tutorial" || w.skipped || idx >= gOrder.length - 1) return;
  w.skipped = true; w.resume = gLeft; gOrder.push(gOrder[idx]); idx++;
  // like the app: "⏱ N s saved" pops over the drawing for a moment, the clock stops, then the next word comes
  if (gTimer) gTimer.stop(); clearInterval(bonusTimer); locked = true; sfx.tick && sfx.tick();
  const chip = $("g-skipchip"); chip.textContent = S("guess_skip_saved", w.resume); chip.classList.remove("go"); void chip.offsetWidth; chip.classList.add("go");
  setTimeout(() => { chip.classList.remove("go"); if (locked && current === "guess") nextGuess(); }, 1100);
};
function endSpot() {
  if (!tutSpot) return;
  const go = tutSpot.go; tutSpot = null;
  $("tut-spot").classList.remove("on"); for (const id of ["jt-first", "jt-count"]) $(id).classList.remove("spot");
  go();
}
function nextGuess() {
  if (gTimer) gTimer.stop(); clearInterval(bonusTimer); locked = false;
  if (idx >= gOrder.length) return finish();
  if (kind === "tutorial" && idx === 2 && !tutSeen.free) { tutSeen.free = true; return coachCard("tutorial_joker_free_title", "tutorial_joker_free_body", "tutorial_generic_button", nextGuess); }
  const w = gw();
  show("guess");
  jk = { first: false, count: false }; renderHint(w); refreshJokers(w);
  $("g-prog").textContent = `${Math.min(answered + 1, round.length)} / ${round.length}`;
  $("g-xp").textContent = `★ +${round.reduce((s, q) => s + (q.xp || 0), 0)} XP`;
  $("g-input").value = "";
  paintGuess();
  const tut = kind === "tutorial", total = tut ? TUT.guessSeconds : guessSeconds(w); let left = w.resume ?? total; delete w.resume; gLeft = left;
  const arc = $("g-arc"); arc.style.transition = "none"; setRing($("g-ring"), arc, $("g-time"), left, total); void arc.getBoundingClientRect(); arc.style.transition = "";
  shownAt = performance.now();
  // Live preview of the speed bonus an answer right now would earn: <2s +3, <4s +2, <6s +1 (the same ladder as wordXp).
  const bonusEl = $("g-bonus"), STAGE = ["#4fd97d", "#2ea043", "#e0c22e", "#e8650f", "#e23b32"];
  const paintBonus = () => {
    const el = (performance.now() - shownAt) / 1000, b = el < 2 ? 3 : el < 4 ? 2 : el < 6 ? 1 : 0;
    bonusEl.textContent = S("xp_live_bonus_format", b); bonusEl.style.background = STAGE[Math.min(4, Math.floor(el / 2))];
  };
  const runClock = () => {
    shownAt = performance.now() - (total - left) * 1000; // a skipped word comes back with the time it had left; its speed bonus still counts from the first look
    clearInterval(bonusTimer); paintBonus(); bonusTimer = setInterval(paintBonus, 250);
    gTimer = runDeadline(takeStartMs(0) + left * 1000, (l) => { left = l; gLeft = l; setRing($("g-ring"), arc, $("g-time"), l, total); if (l > 0 && l <= 3) sfx.tick(); }, () => { gLeft = 0; setRing($("g-ring"), arc, $("g-time"), 0, total); answer(""); });
    $("g-input").focus({ preventScroll: true });
  };
  const lesson = tut && idx < 2 ? (idx === 0 ? ["FIRST_LETTER", "jt-first", "tutorial_joker_first_title", "tutorial_joker_first_body"] : ["LETTER_COUNT", "jt-count", "tutorial_joker_count_title", "tutorial_joker_count_body"]) : null;
  if (lesson) {
    // The clock stands still, the keyboard stays down, and only the joker being taught answers a tap, until it has been used.
    paintBonus(); $("g-input").blur();
    $("tut-t").textContent = S(lesson[2]); $("tut-b").textContent = S(lesson[3]); $("tut-spot").classList.add("on"); $(lesson[1]).classList.add("spot");
    tutSpot = { joker: lesson[0], go: runClock }; layout();
  } else runClock();
}
function answer(text) {
  if (locked || !gw()) return; locked = true; lockedVal = $("g-input").value;
  if (gTimer) gTimer.stop(); clearInterval(bonusTimer);
  const w = gw();
  w.guess = text; w.ms = Math.round(performance.now() - shownAt); w.correct = isCorrect(text, w.text);
  w.points = w.correct ? POINTS + (w.ms < SPEED_MS ? SPEED_BONUS : 0) : 0;
  // XP is not the score: a right word pays by difficulty and speed (XpAwards.wordXp); the daily challenge pays its own total.
  w.xp = w.correct && kind !== "daily" ? Math.round(eco.wordXp(w.difficulty, w.ms) * xpMult) : 0;
  paintRight(); score += w.points; answered++; // idx moves on only after the tick has been shown, so the drawing under it stays the one just answered
  if (w.correct) sfx.correct(); else { sfx.wrong(); vibrate(60); }
  showFeedback(w); setTimeout(() => { hideFeedback(); idx++; if (current === "guess") nextGuess(); }, 1200);
}
// GuessFeedbackOverlay: the badge over the drawing — a tick or a cross, the XP it paid, and the right word after a miss — for 1.2 s
const CHECK = '<svg viewBox="0 0 24 24"><path d="M5 12.5l4.5 4.5L19 7.5" fill="none" stroke="#fff" stroke-width="3.2" stroke-linecap="round" stroke-linejoin="round"/></svg>';
const CROSS = '<svg viewBox="0 0 24 24"><path d="M6 6l12 12M18 6L6 18" fill="none" stroke="#fff" stroke-width="3.2" stroke-linecap="round"/></svg>';
function showFeedback(w) {
  let f = $("g-fb"); if (!f) { f = document.createElement("div"); f.id = "g-fb"; $("g-canvas").append(f); }
  const word = w.text.charAt(0).toLocaleUpperCase(lang) + w.text.slice(1);
  // a slim strip at the top of the drawing (mark, word, XP chip) and a frame in the same colour: the drawing itself stays in view
  f.className = w.correct ? "ok" : "no";
  f.innerHTML = `<div class="card"><div class="ic">${w.correct ? CHECK : CROSS}</div><div class="ans"></div>${w.correct && w.xp > 0 ? `<div class="xp">${S("xp_gained_format", w.xp)}</div>` : ""}</div>`;
  f.querySelector(".ans").textContent = w.correct ? word : S("correct_answer_was", word);
  $("guess").classList.add("fb"); // the field is left alone (no blur, no read-only, no disabled): any of those closes the keyboard, and it does not come back by itself
}
function hideFeedback() { $("guess").classList.remove("fb"); const f = $("g-fb"); if (f) { f.replaceChildren(); f.className = ""; } }
function flash(ok) { const f = $("g-flash"); f.textContent = ok ? "✅" : "❌"; f.classList.remove("go"); void f.offsetWidth; f.classList.add("go"); }
// pressing a button must not take the focus from the answer field, or the keyboard drops (and comes back with the next word)
// iOS Safari still moves the focus on mouse events after a prevented pointerdown, so mousedown is stopped too (not touchstart: that would cancel the tap), and a focus that lands anyway goes back to the field
for (const id of ["g-ok", "jt-first", "jt-count", "jt-skip"]) {
  const b = $(id);
  for (const t of ["pointerdown", "mousedown"]) b.addEventListener(t, (e) => e.preventDefault(), { passive: false });
  b.addEventListener("focus", () => { const i = $("g-input"); if (i && $("guess").classList.contains("on")) i.focus({ preventScroll: true }); });
}
$("g-form").onsubmit = (e) => { e.preventDefault(); answer($("g-input").value); };
let lockedVal = "";
$("g-input").addEventListener("beforeinput", (e) => { if (locked) e.preventDefault(); }); // typing during the tick is swallowed
$("g-input").addEventListener("input", (e) => {
  const el = e.target; if (locked) { el.value = lockedVal; return; } let v = el.value;
  // the first letter is always a capital
  if (v && v[0] !== v[0].toLocaleUpperCase(lang)) { const p = el.selectionStart; v = v[0].toLocaleUpperCase(lang) + v.slice(1); el.value = v; try { el.setSelectionRange(p, p); } catch {} }
  const w = gw(); if (!locked && w && v.trim() && v.trim().toLocaleLowerCase(lang) === w.text.toLocaleLowerCase(lang)) answer(v);
});

// ---------- result ----------
function addRow(parent, strokes, ok, label, sub, pen) {
  const row = document.createElement("div"); row.className = "row-card";
  const cv = document.createElement("canvas"), lb = document.createElement("div"), ic = document.createElement("img");
  lb.className = "lbl"; lb.textContent = label; if (sub) { const s = document.createElement("small"); s.textContent = sub; lb.append(s); }
  ic.src = ok ? "img/rs_ic_check.webp" : "img/rs_ic_x.webp"; ic.alt = "";
  row.append(cv, lb, ic); parent.append(row); fitCanvas(cv); paint(cv, strokes, false, pen || "CLASSIC");
}
function showWaiting() {
  const [a, b, sub] = inLang({ tr: ["Sonuçlar", "hazırlanıyor", "Puanlar hesaplanıyor…"], en: ["Getting your", "results", "Counting the points…"], pt: ["Preparando", "os resultados", "Contando os pontos…"], es: ["Preparando", "resultados", "Contando los puntos…"] });
  $("s-text").innerHTML = `<span>${a}</span><span>${b}<span id="s-dots"><i>.</i><i>.</i><i>.</i></span></span>`;
  $("s-sub").innerHTML = `<b>${sub}</b>`; $("s-back").hidden = true;
  show("search");
}
async function finish() {
  const x = t();
  if (kind === "tutorial") return coachCard("tutorial_finale_title", "tutorial_finale_body", "tutorial_finale_button", endTutorial);
  // the last answer's tick is over and the result is being put together: show a waiting scene at once (instead of the last guess screen
  // hanging for a moment as if another word were coming) if it takes more than a blink
  const waitScene = setTimeout(() => { if (current === "guess") showWaiting(); }, 220);
  const n = round.filter((w) => w.correct).length, xp0 = P.xp, fxp = runeFx(P, "XP");
  if (P.periodId !== periodId()) { P.periodId = periodId(); P.periodXp = 0; }
  // XP is paid per right word by difficulty and speed (see answer()); the XP runes speed up the level, never the league XP.
  eco.addXp(P, round.reduce((s, w) => s + (w.xp || 0), 0), fxp);
  // an offline round with nothing guessed right counts for nothing (no achievement progress, so no achievement reward either)
  if (!(kind === "offline" && n === 0)) achRound(P, { score, words: round.length, perfect: n === round.length });
  if (qmBonus) P.qmDay = todayEpoch();
  const fx = (k) => runeFx(P, k), has = (k) => runeHas(P, k);
  if (kind === "online") { ctx.lastXp = P.xp - xp0; saveP(); refreshHome(); publishLeague(); return submitAndWait(ctx, round, score); }
  publishLeague();
  const me = {
    language: lang, nickname: "Web", wordIds: round.map((w) => w.id),
    perWord: round.map((w) => ({ wordId: w.id, isCorrect: w.correct, responseTimeMs: w.ms, pointsAwarded: w.points })),
    items: round.map((w) => ({ word: w.text, isCorrect: w.correct, strokes: w.strokes, penSkin: P.pen })),
  };
  const minWait = Promise.resolve();
  let opp = null, items = [];
  let stars = 0, dailyRes = null;
  let newStars = 0;
  if (kind === "daily") {
    dailyRes = dailyRecord(P, round.map((w) => w.correct), score);
    // The daily challenge pays its own XP total (times the streak), at the round's XP rate, instead of per-word XP.
    if (dailyRes) { dailyRes.xp = Math.round(dailyRes.xp * xpMult); eco.addXp(P, dailyRes.xp, fxp); if (P.daily.result) P.daily.result.xp = dailyRes.xp; }
  }
  if (kind === "level") {
    stars = starsFor(n, round.length); const k = levelRun.w + ":" + levelRun.l, best = P.levels[k] ?? 0;
    newStars = Math.max(0, stars - best); recordLevel(P, levelRun.w, levelRun.l, stars);
    eco.addXp(P, Math.round(eco.levelCompletionBonus(stars) * xpMult), fxp);
  }
  // nothing a player who may be under 13 draws is uploaded (agegate.js): their round never joins the pool
  if (kind === "quick" && quickOpp) { opp = quickOpp; items = quickItems; if (!childMode()) net.recordRound({ ...me, level: levelFor(P.xp), frameId: P.frame, nickname: P.nick }).catch(() => {}); }
  let duelNote = null, duelRematch = null;
  if (kind === "duel" && duelRun) {
    const run = duelRun;
    if (run.mode === "new") { net.createDuel({ opponentUid: run.opp.uid, opponentName: run.opp.name, items: me.items, challengerScore: score, challengerCorrectCount: n, wordIds: me.wordIds, myName: P.nick }).catch(() => {}); duelNote = S("duel_challenge_sent", run.opp.name); }
    else { opp = { nickname: run.duel.challengerName, totalScore: run.duel.challengerScore, level: 1 }; items = run.duel.items; duelReceived(run.duel, score, n); net.submitDuelResult(run.duel.id, score, n).then(() => { if (run.duel.items.length >= 10) return net.recordFriendDuel(run.duel.challengerUid); }).catch(() => {}); duelRematch = () => ctx.openDuel({ uid: run.duel.challengerUid, name: run.duel.challengerName }); }
  }
  await minWait;
  clearTimeout(waitScene);
  if (kind === "quick" && quickOpp && quickItemsP && !items.length) items = await Promise.race([quickItemsP, new Promise((r) => setTimeout(() => r(quickItems), 2500))]);
  const quickWon = kind === "quick" && !!opp && score > opp.totalScore;
  gainOnce = null;
  // What the round pays in gold — one place, ported from RoundRewards.kt (see economy.js).
  const gold = eco.soloGold({ fx, has, correctInOrder: round.map((w) => w.correct), isDaily: kind === "daily", newStars, dailyStreak: dailyRes ? dailyRes.streak : null, quickWon });
  P.gold += gold.total;
  let wonChest; if (quickWon) wonChest = awardChest(P, (k) => runeHas(P, k)) || null;
  saveP(); refreshHome(); gainOnce = { gold: gold.total, xp: P.xp - xp0 };
  await loadResultStrings();
  show("res2"); sfx.over(); if (wonChest !== undefined) setTimeout(() => wonDialog(ctx, wonChest), 700);
  const lvl = levelFor(P.xp), into = P.xp - xpFor(lvl), need = xpFor(lvl + 1) - xpFor(lvl), l0 = levelFor(xp0);
  const ring = (fid) => () => { const fr = frameRing(frameById(fid)); fr.style.cssText += ";width:100%;height:100%"; return fr; };
  renderResult(ctx, {
    n, total: round.length, score, xp: P.xp - xp0, gold, eventMult: xpEventOnly, stars: kind === "level" ? stars : null, pen: P.pen, nick: P.nick,
    daily: dailyRes, flags: round.map((w) => w.correct),
    level: { level: lvl, before: l0, into, need, toNext: xpFor(lvl + 1) - P.xp, max: lvl >= 100, frac: lvl >= 100 ? 1 : into / need, beforeFrac: l0 === lvl ? (xp0 - xpFor(lvl)) / need : 0 },
    opp, myRing: ring(P.frame), oppRing: ring(opp ? highestFrameFor(opp.level || 1) : "SCRIBBLER"), oppItems: items,
    items: round.map((w) => ({ word: w.text, isCorrect: w.correct, strokes: w.strokes, penSkin: P.pen })),
    note: duelNote, rematch: duelRematch, rematchLabel: S("duel_rematch_action"),
    onHome: () => { show("home"); if (gainOnce) { const g = gainOnce; gainOnce = null; homeGain(g.gold, g.xp); } },
    next: kind === "level" && levelRun && levelRun.l < 10 ? { label: t().nextLevel, fn: () => startLevel(levelRun.w, levelRun.l + 1) } : null,
  });
}

// ---------- navigation ----------
// GameViewModel.forfeitDaily: leaving a daily challenge ends today's chance — what was guessed so far counts, the rest is wrong.
function forfeitDaily() {
  const flags = round.map((w) => !!w.correct), res = dailyRecord(P, flags, score);
  if (res) { res.xp = Math.round(res.xp * xpMult); eco.addXp(P, res.xp, runeFx(P, "XP")); if (P.daily.result) P.daily.result.xp = res.xp; }
  saveP(); refreshHome();
}
function confirmLeave() {
  const quickMatch = kind === "quick" && !!quickOpp, pen = eco.QUICK_MATCH_ABANDON_PENALTY_XP, daily = kind === "daily", online = kind === "online";
  const go = () => { if (dTimer) dTimer.stop(); if (gTimer) gTimer.stop(); if (daily) forfeitDaily(); if (quickMatch) { eco.revokeXp(P, pen); saveP(); refreshHome(); } if (online) leaveLobby(ctx); else show("home"); };
  exitDialog($("stage"), {
    title: quickMatch ? S("quick_match_abandon_title") : daily ? S("daily_exit_title") : S("exit_game_title"),
    message: quickMatch ? S("quick_match_abandon_message", pen) : daily ? S("daily_exit_message_short") : online ? S("exit_online_message") : S("exit_game_message"),
    confirm: quickMatch ? S("quick_match_abandon_confirm", pen) : S("exit_game_confirm"), dismiss: quickMatch ? S("quick_match_abandon_keep") : S("exit_game_cancel"), onConfirm: go,
  });
}
$("d-back").onclick = confirmLeave; $("g-back").onclick = confirmLeave;
$("again").onclick = () => { if (kind === "quick") startQuick(); else show(kind === "level" ? "lvmap" : "home"); };
$("found") && 0;
$("r-back").onclick = () => show("home");
let dailyTick = null;
function refreshDaily() {
  const s = dailyState(P), x = t();
  $("h-dmul").textContent = `🔥 ${s.next}x`;
  $("h-dpips").innerHTML = Array.from({ length: 5 }, (_, i) => { const f = s.result ? s.result.flags[i] : undefined; return `<i class="${f === true ? "ok" : f === false ? "no" : ""}">${f === true ? "✓" : f === false ? "✗" : ""}</i>`; }).join("");
  $("h-dcard").style.filter = s.done ? "none" : "hue-rotate(135deg)";
  $("h-dplay").style.display = s.done ? "none" : ""; $("h-dplay").textContent = x.dailyPlay + " ▸";
  $("h-dcount").style.display = s.done ? "" : "none";
  // the finished card (daily_done_badge): green pill with a tick on the right, and the title lettering outlined in dark green instead of purple
  $("h-ddone").style.display = s.done ? "flex" : "none"; $("h-ddone-t").textContent = S("daily_done_badge");
  $("h-ttl-daily").style.webkitTextStrokeColor = s.done ? "#0b4f2a" : "#2e1a66";
  const tick = () => { const ms = msToMidnight(), z = (n) => String(Math.floor(n)).padStart(2, "0"); $("h-dcount").textContent = `${z(ms / 3600000)}:${z(ms % 3600000 / 60000)}:${z(ms % 60000 / 1000)}`; };
  clearInterval(dailyTick); if (s.done) { tick(); dailyTick = setInterval(tick, 1000); }
}
/** The level line, rank and XP bar for a given XP total: the home screen's numbers, also what the claim animation climbs through. */
function paintLevel(xpVal) {
  const x = t(), lv = levelFor(xpVal), floor = xpFor(lv), ceil = lv >= 100 ? floor : xpFor(lv + 1), into = xpVal - floor, span = ceil - floor;
  const rank = [...RANKS].reverse().find((r) => lv >= r[0]);
  $("h-lvl").textContent = "• " + x.lvl + " " + lv;
  $("h-rank-t").textContent = rank[1] + " " + S(rank[2]);
  $("h-xpnext").textContent = lv >= 100 ? "MAX" : x.toNext(span - into, lv + 1);
  $("h-fill").style.width = (span ? into / span * 100 : 100) + "%"; $("h-barlabel").textContent = `${into} / ${span} XP`;
  return lv;
}
/** After "Ödülü Al": gold and XP climb from what the home screen showed to the real values, with a "+N" floating up beside each (HomePainted.kt). */
/** What the finished round paid, shown ONCE when the player claims it and goes home. */
let gainOnce = null;
function homeGain(goldEarned, xpEarned) {
  goldEarned = Math.max(0, Math.round(goldEarned || 0)); xpEarned = Math.max(0, Math.round(xpEarned || 0));
  if (!goldEarned && !xpEarned) return;
  const g1 = P.gold, x1 = P.xp, g0 = Math.max(0, g1 - goldEarned), x0 = Math.max(0, x1 - xpEarned), t0 = performance.now(), D = 1500;
  const fl = (id, v, txt) => { const e = $(id); e.style.display = v ? "flex" : "none"; if (!v) return; e.textContent = txt; e.classList.remove("go"); void e.offsetWidth; e.classList.add("go"); };
  fl("h-gain-gold", goldEarned, "+" + fmtNum(goldEarned)); fl("h-gain-xp", xpEarned, "+" + fmtNum(xpEarned) + " XP");
  const step = (now) => {
    if (current !== "home") { $("h-gold").textContent = fmtNum(P.gold); paintLevel(P.xp); return; }
    const p = Math.min(1, (now - t0 - 350) / D), e = p <= 0 ? 0 : 1 - Math.pow(1 - p, 3);
    $("h-gold").textContent = fmtNum(g0 + (g1 - g0) * e); paintLevel(Math.round(x0 + (x1 - x0) * e));
    if (p < 1) requestAnimationFrame(step); else { $("h-gold").textContent = fmtNum(g1); paintLevel(x1); }
  };
  $("h-gold").textContent = fmtNum(g0); paintLevel(x0); requestAnimationFrame(step);
}
function refreshHome() {
  const x = t(), lv = levelFor(P.xp);
  $("h-gold").textContent = fmtNum(P.gold);
  try { $("h-pen").textContent = penById(P.pen)[lang]; } catch { $("h-pen").textContent = x.goldLbl; }
  try { const fr = frameRing(frameById(P.frame)); fr.style.cssText += ";width:100%;height:100%"; $("h-avatar").replaceChildren(fr); } catch {}
  $("h-nick").textContent = P.nick; paintLevel(P.xp);
  for (const k of Object.keys(x.tiles)) $("tx-" + k).textContent = x.tiles[k];
// "Çevrimdışı / Oyna" on two lines like "Arkadaşınla / Yarış" (a one-word name stays on one line)
$("tx-offline").style.whiteSpace = "pre-line"; $("tx-offline").textContent = x.tiles.offline.replace(" ", "\n");
  for (const k of ["gold", "chest"]) $("h-soon-" + k).textContent = x.appOnly;
  refreshDaily(); renderChests(ctx);
  // A rune can be bought now: the mascot shows a pulsing badge (MainMenuViewModel.runeReady).
  $("h-rbadge").style.display = anyAffordable(P, P.gold, lv) ? "block" : "none";
  $("h-ttl-gold").textContent = x.adGold; $("h-ttl-daily").textContent = x.daily; $("h-ttl-chest").textContent = x.adChest;
}
function msg(text, extra) {
  $("dlg-text").textContent = text; $("dlg-extra").replaceChildren(...(extra || []));
  $("dlg-no").style.display = "none"; $("dlg-yes").textContent = t().ok;
  $("dialog").classList.remove("hidden");
  $("dlg-yes").onclick = () => { $("dialog").classList.add("hidden"); $("dlg-no").style.display = ""; $("dlg-extra").replaceChildren(); };
}
const soon = (name) => () => msg(`${name} · ${t().soon}`);
// Online sections need the internet; offline ones (Play Offline, Levels) keep working. Same words as the app's offline screen.
const needNet = (fn) => (...a) => { if (navigator.onLine === false) return msg(S("offline_needed") + ". " + S("offline_screen_body")); return fn(...a); };
$("tl-online").onclick = needNet(adultOnly(msg, async () => { if (!(await lockGate(ctx, () => $("tl-online").click()))) return; await ensureWords(); show("onl"); }));
$("on-back").onclick = () => show("home"); $("oj-back").onclick = () => show("onl"); $("oc-back").onclick = () => show("onl");
$("on-create").onclick = () => show("onc"); $("on-join").onclick = () => show("onj");
$("ow-back").onclick = () => { ctx.confirm(t().leaveQ || "?", t().yes, () => leaveLobby(ctx)); };
// the ad-reward tiles live only in the phone app: a tap goes straight to the store page
$("h-veil-gold").onclick = $("h-veil-chest").onclick = () => window.open(PLAY_URL, "_blank", "noopener"); $("h-rank").onclick = () => openRankLadder(ctx); $("h-avatar").onclick = () => openFramePicker(ctx); $("h-pen").onclick = () => openPenPicker(ctx);  $("h-rank").onclick = () => openRankLadder(ctx);
$("h-dplay").onclick = startDaily; $("h-dcard").onclick = () => { if (!dailyState(P).done) startDaily(); };
$("h-runes").onclick = async () => { await loadStoreData(); await loadRunes(); P.runes = P.runes || {}; net.runeConfig().then((d) => { applyRuneConfig(d); if (current === "runes") renderRunes(ctx, true); }).catch(() => {}); show("runes"); }; $("ru-back").onclick = () => show("home");
$("tl-quick").onclick = needNet(() => start("quick")); // open to a player who may be under 13: approved recordings and the AI only $("tl-offline").onclick = async () => { await ensureWords(); show("offs"); };
$("os-back").onclick = () => show("home");
$("tl-levels").onclick = async () => { await loadWorlds(); show("worlds"); };
$("wl-back").onclick = () => show("home"); $("lm-back").onclick = () => show("worlds");
$("tl-store").onclick = async () => { await loadStoreData(); show("store"); };
$("st-back").onclick = () => show("home");
$("tl-ach").onclick = async () => { await loadAchievements(); show("ach"); };
$("ac-back").onclick = () => show("home");
$("tl-league").onclick = needNet(async () => { await loadStoreData(); await loadLeague(); leagueLoaded = false; show("league"); }); // a player who may be under 13 sees the global table (league.js)
$("lg-back").onclick = () => show("home");
$("lg-refresh").onclick = () => { leagueLoaded = false; layout(); };
$("tl-friends").onclick = needNet(adultOnly(msg, () => { show("friends"); openFriends(ctx); }));
$("fr-duel").onclick = () => { stopFriends(); show("duels"); openDuels(ctx); };
$("du-back").onclick = () => { stopDuels(); show("friends"); openFriends(ctx); };
$("fr-back").onclick = () => { stopFriends(); show("home"); };
for (const [id, k] of []) $("tl-" + id).onclick = () => soon(t().tiles[k])();
const soonMsg = () => msg(t().soon);
function rankInfo() {
  const lv = levelFor(P.xp), x = t(), rows = RANKS.map((r) => `${lv >= r[0] ? "✅" : "🔒"} ${r[1]} ${S(r[2])} — ${x.lvl} ${r[0]}`).join("\n");
  msg(rows); $("dlg-text").style.whiteSpace = "pre-line"; $("dlg-text").style.textAlign = "left"; const y = $("dlg-yes"), o = y.onclick; y.onclick = () => { $("dlg-text").style.whiteSpace = ""; $("dlg-text").style.textAlign = ""; o(); };
}
$("tl-settings").onclick = () => show("settings");
$("se-back").onclick = () => show("home");
$("ak-back").onclick = () => show("settings");
$("rp-back").onclick = () => show("settings");
const _oldSettings = () => {
  const mk = (code, label) => { const b = document.createElement("button"); b.className = "chip" + (lang === code ? " on" : ""); b.textContent = label; b.onclick = () => { lang = code; applyLang(); $("dialog").classList.add("hidden"); $("dlg-no").style.display = ""; $("dlg-extra").replaceChildren(); }; return b; };
  msg(t().langTitle, [mk("tr", "Türkçe"), mk("en", "English"), mk("pt", "Português (Brasil)"), mk("es", "Español")]);
};
loadStoreData().then(refreshHome).catch(() => {});
// A name only this account owns (same collection the app uses), claimed once the network is reachable.
setTimeout(async () => { if (P.nickClaimed || childMode()) return; const n = await net.ensureUsername(P.nick).catch(() => null); if (n) { P.nick = n; P.nickClaimed = true; saveP(); refreshHome(); } }, 2500);
setTimeout(() => net.listen("invites", (list) => {
  const inv = list[0]; if (!inv || current === "onw" || current === "draw" || current === "guess") return;
  const tx = S("friends_incoming_invite", inv.fromNickname);
  ctx.confirm(tx, S("friends_accept_invite"), async () => { net.consumeInvite(inv.id).catch(() => {}); const r = await joinWithCode(ctx, inv.roomCode); if (r !== "ok") msg(joinErrorText(r)); });
  $("dlg-no").onclick = () => { net.consumeInvite(inv.id).catch(() => {}); $("dialog").classList.add("hidden"); };
}).catch(() => {}), 4000);
applyLang();
setTimeout(() => net.economyConfig().then((d) => eco.applyConfig(d)).catch(() => {}), 1800);
initPhoneBack(ctx);
ctx.endWord = () => current === "draw" && finishDraw(); // tests: ends the word on the clock without waiting for it (timed rounds have no button, as in the app)
window.__karalak = ctx; // handle for the visual checks in docs/web-parity.md (opens dialogs and scenes without playing a round)
loadStrings().then(() => { applyLang(); }).catch(() => {});
// Maintenance mode (config/maintenance, set from the app's developer panel): a card over the whole game while it is on.
{
  let mt = null;
  const paint = (d) => {
    const on = !!(d && d.on === true);
    if (!on) { if (mt) { mt.remove(); mt = null; } return; }
    if (!mt) { mt = document.createElement("div"); mt.id = "maint"; mt.className = "maint"; document.body.appendChild(mt); }
    const until = Number(d.untilMillis) || 0;
    const back = until > Date.now() ? `<p class="maint-until">${S("maintenance_until", new Date(until).toLocaleTimeString(locale(), { hour: "2-digit", minute: "2-digit" }))}</p>` : "";
    mt.innerHTML = `<div class="maint-card"><h2>${S("maintenance_title")}</h2><p>${S("maintenance_message")}</p>${back}</div>`;
  };
  let last = null;
  net.watchMaintenance((d) => { last = d; loadStrings().then(() => paint(last)).catch(() => paint(last)); });
}
// A signed-in browser picks up the cloud save (when it holds more) and keeps it current; hiding the page uploads at once.
setTimeout(() => syncNow(ctx).then((r) => { if (r === "restored") { refreshHome(); if (current === "home") show("home"); } }), 2500);
document.addEventListener("visibilitychange", () => { if (document.visibilityState === "hidden") scheduleBackup(ctx, true); });
loadRunes().then(() => refreshHome()).catch(() => {});
/** Runs [fn] [delay] ms after the opening scene has lifted (SplashHandOff.brandSplashDone in the app): a window opened earlier would sit over it. */
function afterSplash(fn, delay = 0) {
  const go = () => setTimeout(fn, delay);
  if (!document.getElementById("splash")) return go();
  const t = setInterval(() => { if (!document.getElementById("splash")) { clearInterval(t); go(); } }, 100);
}
if (!P.tutorialDone) { show("welcome"); $("w-go").onclick = startTutorial; $("w-skip").onclick = () => { P.tutorialDone = true; saveP(); show("home"); if (legalNeeded()) openAgeGate(stage); }; } else { show("home"); afterSplash(() => { if (legalNeeded()) openAgeGate(stage); else if (current === "home") dailyRescue(ctx, () => {}); }, 600); afterSplash(() => { if (current === "home" && !legalNeeded()) checkPenalties(ctx); }, 2500); afterSplash(() => { if (current === "home" && !legalNeeded() && !childMode()) checkStreakPrompt(ctx); }, 6000); }
// The game is served at "/" while the worker file lives in /oyna/, so there it asks for the whole site (allowed by the
// Service-Worker-Allowed header in firebase.json); opened as /oyna/ it keeps its own folder.
if ("serviceWorker" in navigator) navigator.serviceWorker.register("sw.js", location.pathname.startsWith("/oyna/") ? undefined : { scope: "/" }).catch(() => {});
// After the home screen is up, quietly fetch the pictures of the screens people open most (skipped on data saver).
setTimeout(() => {
  if (navigator.connection && navigator.connection.saveData) return;
  const list = ["bg_draw", "bg_guess", "bg_result_wood", "bg_qm_search", "st_bg", "rs_head", "bg_league", "bg_offline", "bg_race2"];
  let i = 0; const next = () => { if (i >= list.length) return; const im = new Image(); im.onload = im.onerror = () => setTimeout(next, 400); im.src = `img/${list[i++]}.webp`; };
  (window.requestIdleCallback || ((f) => setTimeout(f, 1)))(next);
}, 3500);

// Quietly pulls in the pictures of the other scenes while the player is on the home screen (three at a time, only when the line is idle
// and "data saver" is off), so a scene opens with its background already there instead of building up piece by piece.
function warmImages() {
  if (navigator.connection && navigator.connection.saveData) return;
  const urls = [], seen = new Set(), add = (u) => { if (u && !seen.has(u)) { seen.add(u); urls.push(u); } };
  for (const id of ["draw", "guess", "search", "onfin", "found", "store", "settings", "league", "friends", "onl", "onc", "onj", "offs", "onw", "ach", "worlds", "lvmap", "runes", "account", "report", "duels", "res2", "result"]) {
    document.querySelectorAll("#" + id + " img[data-src]").forEach((i) => add(localImg(i.dataset.src)));
  }
  // painted windows are built by script, so no stylesheet or tag mentions them: fetch them too, or the first open shows the words before the picture
  for (const n of ["exit_game_dialog", "exit_dialog", "buy_frame", "joker_buy_first", "joker_buy_count", "joker_buy_time", "ls_frame", "ls_btn_claim", "ls_btn_great", "st_daily_full", "st_card_joker", "rs_dialog_bg", "rs_level_blank", "friends_handshake", "lobby_crown", "lobby_adduser", "lobby_hourglass"]) add(`img/${n}.webp`);
  try { for (const sh of document.styleSheets) for (const r of sh.cssRules) for (const m of (r.cssText || "").matchAll(/url\(["']?(img\/[^"')]+)/g)) add(m[1]); } catch {}
  let next = 0;
  const pump = () => {
    if (next >= urls.length) { if (next++ === urls.length) warmMedia(); return; }
    const img = new Image(); img.onload = img.onerror = () => (window.requestIdleCallback ? requestIdleCallback(pump, { timeout: 800 }) : setTimeout(pump, 60));
    img.src = urls[next++];
  };
  for (let k = 0; k < 3; k++) pump();
}
addEventListener("load", () => setTimeout(() => (window.requestIdleCallback ? requestIdleCallback(warmImages, { timeout: 4000 }) : warmImages()), 1500));
// The Firebase SDK (sign-in, database: ~300 KB) is fetched only after the first screen is up.
addEventListener("load", () => { try { net.reportBoot(Math.round(performance.now())); } catch {} });
addEventListener("load", () => setTimeout(() => { for (const f of ["firebase-app", "firebase-auth", "firebase-firestore"]) { const l = document.createElement("link"); l.rel = "modulepreload"; l.href = `https://www.gstatic.com/firebasejs/10.14.1/${f}.js`; document.head.append(l); } }, 600));
// After the pictures: the first music track and the most common chest film, so neither stalls the first time it is needed (skipped on slow lines).
function warmMedia() {
  const c = navigator.connection; if (c && (c.saveData || /(^|-)(2g|3g)$/.test(c.effectiveType || ""))) return;
  for (const u of ["audio/music_1.m4a", "video/chest_open_apprentice.mp4"]) fetch(u).then((r) => r.arrayBuffer()).catch(() => {});
}

// A slim "get the app" bar on the home screen: Android gets the Play Store button, an iPhone gets the add-to-home-screen hint
// (there is no iOS app yet), a computer gets the Play link. It slides in a few seconds after the home screen is up, goes away by
// itself, and a tap on x silences it for a week.
(function appBar() {
  const KEY = "appbarHiddenUntil", ua = navigator.userAgent || "";
  const ios = /iPhone|iPad|iPod/i.test(ua) || (navigator.platform === "MacIntel" && navigator.maxTouchPoints > 1), android = /Android/i.test(ua);
  const standalone = (window.matchMedia && matchMedia("(display-mode: standalone)").matches) || navigator.standalone === true;
  const T = {
    tr: { app: "Karalak uygulamasını indir, ödülleri orada kazan!", get: "İndir", ios: "Karalak'ı ana ekranına ekle: Paylaş simgesine, sonra “Ana Ekrana Ekle”ye dokun." },
    en: { app: "Get the Karalak app and claim rewards there!", get: "Get it", ios: "Add Karalak to your home screen: tap Share, then “Add to Home Screen”." },
    pt: { app: "Baixe o app do Karalak e ganhe as recompensas lá!", get: "Baixar", ios: "Adicione o Karalak à tela inicial: toque em Compartilhar e depois em “Adicionar à Tela de Início”." },
    es: { app: "¡Descarga la app de Karalak y gana las recompensas ahí!", get: "Descargar", ios: "Agrega Karalak a tu pantalla de inicio: toca Compartir y luego “Agregar a inicio”." },
  };
  const dialogOpen = () => !!document.querySelector("#pick:not(.hidden), #dialog:not(.hidden), .aw-ov, .ex-ov");
  const hiddenUntil = () => { try { return +localStorage.getItem(KEY) || 0; } catch { return 0; } };
  let shown = false, timer = 0;
  const bar = $("appbar"), hide = (forWeek) => { bar.classList.remove("on"); clearTimeout(timer); if (forWeek) { try { localStorage.setItem(KEY, String(Date.now() + 7 * 864e5)); } catch {} } };
  $("ab-x").onclick = () => hide(true);
  function maybeShow() {
    if (shown || standalone || current !== "home" || Date.now() < hiddenUntil() || P.tutorialDone !== true) return;
    if (dialogOpen()) { setTimeout(maybeShow, 3000); return; }
    shown = true;
    const x = T[lang] || T.en;
    $("ab-t").textContent = ios ? x.ios : x.app;
    const go = $("ab-go"); go.textContent = ios ? "" : x.get; go.href = PLAY_URL;
    bar.classList.add("on"); timer = setTimeout(() => hide(false), 12000);
  }
  afterSplash(maybeShow, 5000);
  // leaving the home screen takes the bar away
  new MutationObserver(() => { if (current !== "home" || dialogOpen()) hide(false); }).observe($("stage"), { subtree: true, attributes: true, attributeFilter: ["class"] });
})();
