/**
 * Google Play reviews, read and answered from the developer panel (the "Play yorumları" tool), hourly from GitHub Actions.
 *
 * Play's API shows the written reviews of the last seven days (created or changed in them), translated into Turkish when
 * they were written in another language. Each run:
 *  1. posts the replies the developer approved in the panel (playReviews/{id}.status "approved");
 *  2. reads the week's reviews, and for each one that is new or changed since the last run decides:
 *     - four or five stars, nothing that reads like a problem, a wish or a "but", in Turkish, English, Portuguese or
 *       Spanish: a short thank-you in the review's language goes out at once (one of three per language, picked by the
 *       review, so replies do not all read the same), unless the developer switched that off (playMeta/settings.autoReply);
 *     - anything else (three stars or fewer, a crash, ads, lost progress, a suggestion, another language): it waits in
 *       the panel with a prepared draft, which the developer edits or rewrites (with the phone's AI key) and approves;
 *  3. leaves a summary (playMeta/reviews) for the panel, the alerts and the morning digest.
 *
 * Google itself discourages automated replies (the API documentation says so), which is why only the plainly happy
 * reviews get one, why it can be switched off, and why every other reply is a person's decision.
 *
 * Cost: Firestore reads only for reviews that changed since the last run (the summary remembers what it saw), a few API
 * calls an hour (the quotas are 200 reads an hour and 2,000 replies a day), nothing paid.
 */
import { logger } from "firebase-functions";
import * as admin from "firebase-admin";
import { Api, SCOPES, describe, googleClient, query, setupHint } from "./google";

type Db = admin.firestore.Firestore;

export const PACKAGE = "com.sualtikasifi.cizimhafiza";
export const REVIEWS = "playReviews";
export const SETTINGS = "playMeta/settings";
export const SUMMARY = "playMeta/reviews";
/** Play cuts replies at about 350 characters. */
export const MAX_REPLY = 350;
/** Replies sent in one run, approved ones first: the rest wait for the next hour. */
export const MAX_POSTS = 30;
/** Pages of 100 reviews read per run: far more than a week brings. */
const MAX_PAGES = 5;
/** After Play refused a reply for want of permission, how long until the next try. */
const REPLY_RETRY_MS = 6 * 3_600_000;

const API = `https://androidpublisher.googleapis.com/androidpublisher/v3/applications/${PACKAGE}/reviews`;

export type Lang = "tr" | "en" | "pt" | "es";
export const LANGS: Lang[] = ["tr", "en", "pt", "es"];
export type Kind = "thanks" | "suggestion" | "problem" | "neutral";
export type Status = "pending" | "approved" | "replied" | "skipped" | "failed";

export interface PlayReview {
  id: string;
  author: string;
  stars: number;
  /** As Play gives it with translationLanguage=tr: the Turkish translation when it was translated, else as written. */
  text: string;
  /** The review as written, when Play translated it ("" otherwise). */
  original: string;
  /** The reviewer's device language ("pt_BR", "" when Play does not say). */
  deviceLang: string;
  /** When the reviewer last changed it. */
  modified: number;
  appVersion: string;
  device: string;
  android: number;
  thumbsUp: number;
  /** The reply on Play, if there is one, and when it was last changed (0 when none). */
  reply: string;
  replied: number;
}

const num = (v: unknown): number => {
  const n = typeof v === "string" ? Number(v) : v;
  return typeof n === "number" && Number.isFinite(n) ? n : 0;
};
const str = (v: unknown): string => (typeof v === "string" ? v : "");
const clip = (s: string, n: number): string => (s.length > n ? s.slice(0, n - 1) + "…" : s);
const stamp = (v: unknown): number => {
  const o = (v ?? {}) as { seconds?: unknown; nanos?: unknown };
  return num(o.seconds) * 1000 + Math.floor(num(o.nanos) / 1e6);
};
/** Play joins a review's title and body with a tab. */
const tidy = (s: string): string => s.split("\t").map((p) => p.trim()).filter(Boolean).join("\n").trim();

/** Pure: one review from Play's list, or null when it has no review text. */
export function parseReview(raw: unknown): PlayReview | null {
  const r = (raw ?? {}) as Record<string, unknown>;
  const id = str(r.reviewId);
  const comments = (Array.isArray(r.comments) ? r.comments : []) as Array<Record<string, unknown>>;
  const user = comments.find((c) => c?.userComment)?.userComment as Record<string, unknown> | undefined;
  if (!id || !user) return null;
  const dev = comments.find((c) => c?.developerComment)?.developerComment as Record<string, unknown> | undefined;
  const meta = (user.deviceMetadata ?? {}) as Record<string, unknown>;
  const name = str(user.appVersionName);
  const code = num(user.appVersionCode);
  return {
    id,
    author: str(r.authorName).trim(),
    stars: Math.min(5, Math.max(0, Math.round(num(user.starRating)))),
    text: tidy(str(user.text)),
    original: tidy(str(user.originalText)),
    deviceLang: str(user.reviewerLanguage),
    modified: stamp(user.lastModified),
    appVersion: name ? (code ? `${name} (${code})` : name) : code ? String(code) : "",
    device: str(meta.productName) || str(user.device),
    android: num(user.androidOsVersion),
    thumbsUp: num(user.thumbsUpCount),
    reply: dev ? str(dev.text).trim() : "",
    replied: dev ? stamp(dev.lastModified) || 1 : 0,
  };
}

// ---------------------------------------------------------------- language

const words = (text: string): string[] => text.toLowerCase().split(/[^\p{L}\p{N}']+/u).filter(Boolean);

const hint = (letters: RegExp, list: string) => ({ letters, words: new Set(list.split(" ")) });

/** Common words of each language (a word may belong to two), and the letters only it uses. */
const HINTS: Record<Lang, { letters: RegExp; words: Set<string> }> = {
  tr: hint(/[ğışİĞŞı]/g, "çok güzel oyun oyunu oyunun bir ve bu ama harika süper iyi değil için ile gibi mükemmel eğlenceli bayıldım " +
    "beğendim teşekkürler olmuş reklam bence kesinlikle tavsiye ederim güzeldi seviyorum arkadaşlarla çizim kelime daha ben keşke " +
    "lütfen yok var kötü berbat sürekli neden niye oyunu çok"),
  en: hint(/(?!)/g, "the and is it game very good great fun love but this to of nice awesome app play really so with my you best " +
    "amazing i i'm it's please add more many too words ads cool like can't don't not would should could ever friends drawing draw " +
    "guess time excellent perfect bad fix keeps crashes lol wow thanks thank for an in on when what why how make get has have just " +
    "only there they we be are was"),
  pt: hint(/[ãõ]/g, "muito jogo não nao é bom legal adorei gostei mas com uma um que ótimo otimo demais amei melhor você voce pra " +
    "isso jogar divertido show mais palavras amigos desenhar desenho eu meu esse este ele tem está tá só também tambem quando " +
    "porque por favor pelo pela às os do da dos das na em sim bem ruim trava anúncio anúncios propaganda"),
  es: hint(/[ñ¿¡]/g, "muy juego es bueno me encanta pero con una que genial mucho gusta lo el la los las y jugar mejor está esta " +
    "divertido en del al para por favor porque cuando palabras amigos dibujar dibujo yo mi este tiene hay solo también tambien " +
    "más excelente bien malo anuncios"),
};

/** Pure: the language a short text is most likely in, among the four the replies are written in; null when unsure. */
export function guessLanguage(text: string): Lang | null {
  const ws = words(text);
  const score = (l: Lang) => ws.filter((w) => HINTS[l].words.has(w)).length + 2 * (text.match(HINTS[l].letters)?.length ?? 0);
  // "divertido" and the like are both Portuguese and Spanish: a word counts for each language it belongs to
  const ranked = LANGS.map((l) => [l, score(l)] as const).sort((a, b) => b[1] - a[1]);
  if (ranked[0][1] === 0 || ranked[0][1] === ranked[1][1]) return null;
  return ranked[0][0];
}

/**
 * Pure: the language to answer in: what the review is written in when that is clear, else the reviewer's device language,
 * else Turkish when Play did not translate it (it was written in Turkish) and English when it did. [sure] is false for
 * that last guess: a few words in no clear language, from a device that does not say: no automatic reply then.
 */
export function languageOf(r: PlayReview): { lang: string; sure: boolean } {
  const guessed = guessLanguage(r.original || r.text);
  if (guessed) return { lang: guessed, sure: true };
  const device = r.deviceLang.slice(0, 2).toLowerCase();
  if (/^[a-z]{2}$/.test(device)) return { lang: device, sure: true };
  return { lang: r.original ? "en" : "tr", sure: false };
}

export const replyLanguage = (r: PlayReview): string => languageOf(r).lang;

// ---------------------------------------------------------------- what the review says

/** A word as written (exact) or a stem (a word that starts with it); case and accents as given. */
const exact = (alts: string) => new RegExp(`(?<![\\p{L}\\p{N}])(?:${alts})(?![\\p{L}\\p{N}])`, "iu");
const stem = (alts: string) => new RegExp(`(?<![\\p{L}\\p{N}])(?:${alts})`, "iu");

/** The labels the panel shows; "öneri" alone still waits for a reply, but with a thank-you draft. */
export const FLAG = {
  crash: "çökme/donma",
  open: "açılmıyor/giriş",
  bug: "hata",
  ads: "reklam",
  money: "ödeme",
  progress: "ilerleme kaybı",
  wish: "öneri",
  negative: "olumsuz",
} as const;

const PROBLEMS: Record<Lang, Array<[string, RegExp]>> = {
  tr: [
    [FLAG.crash, stem("çök|kapan[ıi]yor|kapand[ıi]|don(?:uyor|ma|du|up|ar)|kas(?:ıyor|ma|tı|ıntı)|atıyor|yavaş")],
    [FLAG.open, stem("açılm(?:ıyor|adı|ıyo)|gir(?:emiyorum|emedim|ilmiyor)|bağlan(?:amıyor|mıyor|tı)|yüklenm(?:iyor|edi)")],
    // "hatasız", "sorunsuz", "reklamsız": without the thing, which is praise
    [FLAG.bug, stem("hata(?!s[ıi]z)|bug|sorun(?!suz)|problem(?!s[ıi]z)|arıza|düzelt|çalışm(?:ıyor|adı)|olmuyor")],
    [FLAG.ads, stem("reklam(?!s[ıi]z)")],
    [FLAG.money, stem("para(?:m|yı|lı|sını)?(?![\\p{L}])|ödeme|satın|ücret|iade")],
    [FLAG.progress, stem("kaybol|silindi|sıfırlan|yok oldu")],
    [FLAG.wish, stem("keşke|eklen|ekley|olsa(?![\\p{L}])|gelsin|lütfen|öneri|rica")],
    [FLAG.negative, exact("ama|fakat|ancak|kötü|berbat|rezalet|sıkıcı|saçma|beğenmedim|yetersiz")],
  ],
  en: [
    [FLAG.crash, stem("crash|freez|lag|stuck|kicks? me out|keeps closing|slow")],
    [FLAG.open, stem("won'?t (?:open|load|start)|can'?t (?:open|log|sign|play|connect)|doesn'?t (?:open|work|load)|not (?:working|loading|opening)|log ?in|sign ?in")],
    [FLAG.bug, stem("bug|glitch|error|problem|issue|broken|fix")],
    [FLAG.ads, exact("ads?|advert\\w*|commercials?")],
    [FLAG.money, stem("money|paid|pay(?![\\p{L}])|purchase|refund|charged|subscription")],
    [FLAG.progress, stem("lost|reset|progress|deleted|disappeared")],
    [FLAG.wish, exact("please|add|should|wish|suggest\\w*|would be (?:nice|great|better|cool)|more words")],
    [FLAG.negative, exact("but|however|though|bad|terrible|worst|boring|annoying|hate|awful|trash|garbage|scam")],
  ],
  pt: [
    [FLAG.crash, stem("trav(?:a|ando|ou)|fecha(?:ndo)? sozinho|crash|congel|lento|lag")],
    [FLAG.open, stem("n[ãa]o (?:abre|consigo|carrega|funciona|entra)|login")],
    [FLAG.bug, stem("bug|erro|problema|defeito|consert|arrum")],
    [FLAG.ads, stem("an[úu]ncio|propaganda")],
    [FLAG.money, stem("dinheiro|paguei|pagar|compra|reembolso|cobr")],
    [FLAG.progress, stem("perdi(?![\\p{L}])|perdeu|sumiu|sumiram|apag|resetou|progresso")],
    [FLAG.wish, stem("por favor|deveria|adicion|coloquem|colocar|poderia|queria que|sugest|mais palavras")],
    [FLAG.negative, exact("mas|por[ée]m|ruim|horr[íi]vel|p[ée]ssimo|chato|lixo|odiei")],
  ],
  es: [
    [FLAG.crash, stem("se cierra|se cerr|se traba|se congela|crash|lento|lag")],
    [FLAG.open, stem("no (?:abre|puedo|carga|funciona|entra)|iniciar sesi[óo]n|login")],
    [FLAG.bug, stem("bug|error|fallo|falla|problema|arregl")],
    [FLAG.ads, stem("anuncio|publicidad|propaganda")],
    [FLAG.money, stem("dinero|pagu[ée]|pagar|compra|reembolso|cobr")],
    [FLAG.progress, stem("perd[íi](?![\\p{L}])|perdi[óo]|se borr|desapareci|progreso|reinici")],
    [FLAG.wish, stem("por favor|deber[íi]an|agreg|añad|pongan|ojal[áa]|sugier|m[áa]s palabras")],
    [FLAG.negative, exact("pero|sin embargo|malo|horrible|p[ée]simo|aburrido|basura|odio")],
  ],
};

const isLang = (l: string): l is Lang => (LANGS as string[]).includes(l);

/**
 * Pure: what in the review asks for a person rather than a thank-you. The Turkish words are looked for in the Turkish
 * text (Play's translation, or the review itself), the review's own language's words in the review as written.
 */
export function flagsOf(r: PlayReview, lang = replyLanguage(r)): string[] {
  const found = new Set<string>();
  const check = (l: Lang, text: string) => {
    for (const [label, re] of PROBLEMS[l]) if (re.test(text)) found.add(label);
  };
  const written = guessLanguage(r.text);
  if (r.original) {
    check("tr", r.text);
    if (isLang(lang)) check(lang, r.original);
  } else if (written) {
    check(written, r.text);
  } else {
    // a few words in no clear language: the words of all four, to be safe
    for (const l of LANGS) check(l, r.text);
  }
  return Object.values(FLAG).filter((f) => found.has(f));
}

export function kindOf(stars: number, flags: string[]): Kind {
  if (flags.some((f) => f !== FLAG.wish)) return "problem";
  if (flags.includes(FLAG.wish)) return "suggestion";
  return stars >= 4 ? "thanks" : "neutral";
}

// ---------------------------------------------------------------- replies

/** The replies, by kind and language. Every one is under Play's 350 characters (a test checks). No names: they read the same to anyone. */
export const TEMPLATES: Record<Kind, Record<Lang, string[]>> = {
  thanks: {
    tr: [
      "Güzel yorumunuz için çok teşekkür ederiz! Karalak'ı sevmenize çok sevindik. Yeni kelimeler ve modlar üzerinde çalışmaya devam ediyoruz. İyi eğlenceler!",
      "Teşekkürler! Çizimlerinizle Karalak'ı herkes için daha eğlenceli hâle getiriyorsunuz. Bir fikriniz olursa Ayarlar'daki Sorun Bildir bölümünden bize yazabilirsiniz.",
      "Desteğiniz için çok teşekkür ederiz! Arkadaşlarınızla düello yapmayı da unutmayın. Keyifli çizimler!",
    ],
    en: [
      "Thank you so much for the kind review! We're really glad you enjoy Karalak. We keep working on new words and modes. Have fun!",
      "Thanks! Your drawings make Karalak more fun for everyone. If you have an idea, write to us from Report a Bug in Settings.",
      "Thank you for your support! Don't forget to challenge your friends to a duel. Happy drawing!",
    ],
    pt: [
      "Muito obrigado pela avaliação! Ficamos muito felizes que você esteja curtindo o Karalak. Seguimos trabalhando em novas palavras e modos. Divirta-se!",
      "Obrigado! Seus desenhos deixam o Karalak mais divertido para todo mundo. Se tiver uma ideia, escreva pra gente em Relatar um Problema, nos Ajustes.",
      "Obrigado pelo apoio! Não esqueça de desafiar seus amigos para um duelo. Bons desenhos!",
    ],
    es: [
      "¡Muchas gracias por tu reseña! Nos alegra mucho que disfrutes Karalak. Seguimos trabajando en nuevas palabras y modos. ¡Diviértete!",
      "¡Gracias! Tus dibujos hacen Karalak más divertido para todos. Si tienes una idea, escríbenos desde Reportar un Problema, en Ajustes.",
      "¡Gracias por tu apoyo! No olvides retar a tus amigos a un duelo. ¡Que disfrutes dibujando!",
    ],
  },
  suggestion: {
    tr: ["Güzel yorumunuz ve öneriniz için çok teşekkürler! Önerinizi not aldık, sonraki güncellemelerde değerlendireceğiz. Başka fikirleriniz olursa Ayarlar'daki Sorun Bildir bölümünden bize yazabilirsiniz."],
    en: ["Thank you for the kind review and the suggestion! We've noted it and will consider it for upcoming updates. If you have more ideas, write to us from Report a Bug in Settings."],
    pt: ["Muito obrigado pela avaliação e pela sugestão! Anotamos e vamos considerar nas próximas atualizações. Se tiver mais ideias, escreva pra gente em Relatar um Problema, nos Ajustes."],
    es: ["¡Muchas gracias por tu reseña y tu sugerencia! La anotamos y la tendremos en cuenta en próximas actualizaciones. Si tienes más ideas, escríbenos desde Reportar un Problema, en Ajustes."],
  },
  problem: {
    tr: ["Yorumunuz için teşekkür ederiz, yaşadığınız sorun için üzgünüz. Düzeltebilmemiz için Ayarlar'daki Sorun Bildir bölümünden bize ayrıntıları yazabilir misiniz? Her bildirimi okuyor, en kısa sürede dönüş yapıyoruz."],
    en: ["Thanks for your review, and sorry for the trouble. Could you tell us more from Report a Bug in Settings so we can fix it? We read every report and get back as soon as we can."],
    pt: ["Obrigado pela avaliação e desculpe pelo problema. Pode nos contar mais em Relatar um Problema, nos Ajustes, para que possamos corrigir? Lemos todos os relatos e respondemos o quanto antes."],
    es: ["Gracias por tu reseña y perdona las molestias. ¿Puedes contarnos más desde Reportar un Problema, en Ajustes, para que podamos solucionarlo? Leemos todos los reportes y respondemos lo antes posible."],
  },
  neutral: {
    tr: ["Yorumunuz için teşekkür ederiz! Karalak'ı daha iyi hâle getirmek için neyi değiştirmemizi istersiniz? Ayarlar'daki Sorun Bildir bölümünden bize yazarsanız çok seviniriz."],
    en: ["Thanks for your review! What would make Karalak better for you? We'd love to hear from you through Report a Bug in Settings."],
    pt: ["Obrigado pela avaliação! O que deixaria o Karalak melhor para você? Adoraríamos saber em Relatar um Problema, nos Ajustes."],
    es: ["¡Gracias por tu reseña! ¿Qué haría Karalak mejor para ti? Nos encantaría saberlo desde Reportar un Problema, en Ajustes."],
  },
};

/** A stable pick among a few replies: the same review always gets the same one. */
function pick<T>(items: T[], seed: string): T {
  let h = 0;
  for (let i = 0; i < seed.length; i++) h = (h * 31 + seed.charCodeAt(i)) | 0;
  return items[Math.abs(h) % items.length];
}

export function templateFor(kind: Kind, lang: string, seed: string): string {
  return pick(TEMPLATES[kind][isLang(lang) ? lang : "en"], seed);
}

export interface Decision {
  status: Status;
  /** Send this reply now (an automatic thank-you). */
  autoReply?: string;
  kind: Kind;
  flags: string[];
  lang: string;
  draft: string;
  /** Why it waits for the developer, in the panel's words. */
  reason: string;
}

/**
 * Pure: what to do with a review that is new or changed since the last run, given what the panel already decided about
 * it (its playReviews document, if any).
 */
export function decide(r: PlayReview, existing: Record<string, unknown> | undefined, autoReply: boolean): Decision {
  const { lang, sure } = languageOf(r);
  const flags = flagsOf(r, lang);
  const kind = kindOf(r.stars, flags);
  const draft = templateFor(kind, lang, r.id);
  const base = { kind, flags, lang, draft };
  const before = str(existing?.status) as Status | "";
  if (r.replied > 0) {
    // the reviewer changed a low review after it was answered: worth a second look
    if (r.modified > r.replied && r.stars <= 3 && before !== "skipped") {
      return { ...base, status: "pending", reason: "Yanıttan sonra güncellendi" };
    }
    return { ...base, status: "replied", reason: "" };
  }
  // what the panel or an earlier run already settled stays settled; an approved reply goes out with the next run
  if (before === "approved" || before === "replied" || before === "skipped" || before === "failed") {
    return { ...base, status: before, reason: str(existing?.reason) };
  }
  if (kind === "thanks" && isLang(lang) && sure) {
    if (autoReply) return { ...base, status: "replied", autoReply: draft, reason: "" };
    return { ...base, status: "pending", reason: "Otomatik yanıt kapalı" };
  }
  const reason = !isLang(lang)
    ? `Dil: ${lang} (taslak İngilizce)`
    : !sure
      ? "Dili belli değil"
      : flags.length > 0
      ? flags.join(", ")
      : r.stars <= 3 ? `${r.stars} yıldız` : "";
  return { ...base, status: "pending", reason };
}

/** Pure: what the summary remembers of a review, to know next hour whether it changed. */
export const fingerprint = (r: PlayReview): string => `${r.modified}:${r.replied}`;

// ---------------------------------------------------------------- Play

/** Review ids look like "gp:AOqpTO...": the colon stays as it is in the path. */
const idPath = (id: string): string => encodeURIComponent(id).replace(/%3A/gi, ":");

export async function listReviews(api: Api): Promise<PlayReview[]> {
  const out: PlayReview[] = [];
  let token: string | undefined;
  for (let page = 0; page < MAX_PAGES; page++) {
    const res = await api.json<{ reviews?: unknown[]; tokenPagination?: { nextPageToken?: string } }>(
      "GET",
      `${API}${query({ maxResults: 100, translationLanguage: "tr", token })}`,
    );
    for (const raw of res.reviews ?? []) {
      const r = parseReview(raw);
      if (r) out.push(r);
    }
    token = res.tokenPagination?.nextPageToken;
    if (!token) break;
  }
  return out;
}

export async function postReply(api: Api, id: string, text: string): Promise<string> {
  const res = await api.json<{ result?: { replyText?: string } }>("POST", `${API}/${idPath(id)}:reply`, { replyText: text });
  return str(res.result?.replyText) || text;
}

// ---------------------------------------------------------------- the job

export interface NewestEntry { id: string; stars: number; text: string; modified: number }

/** Pure: the week's reviews in figures, for the panel's header and the digest. */
export function weekOf(reviews: PlayReview[]): { count: number; avg: number; stars: number[]; replied: number } {
  const stars = [0, 0, 0, 0, 0];
  for (const r of reviews) if (r.stars >= 1) stars[r.stars - 1]++;
  const rated = reviews.filter((r) => r.stars >= 1);
  const avg = rated.length > 0 ? Math.round((rated.reduce((s, r) => s + r.stars, 0) / rated.length) * 10) / 10 : 0;
  return { count: reviews.length, avg, stars, replied: reviews.filter((r) => r.replied > 0).length };
}

const reviewFields = (r: PlayReview) => ({
  author: clip(r.author, 80),
  stars: r.stars,
  text: clip(r.text, 4000),
  original: clip(r.original, 4000),
  deviceLang: r.deviceLang,
  modified: r.modified,
  appVersion: r.appVersion,
  device: clip(r.device, 80),
  android: r.android,
  thumbsUp: r.thumbsUp,
});

export interface ReviewsRun { fetched: number; changed: number; posted: number; pending: number; setupNeeded: boolean }

/**
 * Hourly (with the panel's commands, at :47, before admin-watch so a review waiting for a decision can be pushed in the
 * same run). [api] defaults to a client signed by the jobs' service account.
 */
export async function runPlayReviews(db: Db = admin.firestore(), now = Date.now(), api: Api | null = googleClient([SCOPES.play])): Promise<ReviewsRun> {
  if (!api) throw new Error("No service account to call Google Play with (GOOGLE_APPLICATION_CREDENTIALS)");
  const [settingsSnap, summarySnap] = await Promise.all([db.doc(SETTINGS).get(), db.doc(SUMMARY).get()]);
  const autoReply = settingsSnap.get("autoReply") !== false;
  const prev = (summarySnap.data() ?? {}) as Record<string, unknown>;
  const account = api.account.client_email;
  let replyBlockedUntil = num(prev.replyBlockedUntil);
  let replyDenied = replyBlockedUntil > now ? str(prev.replyDenied) : "";
  let posts = 0;
  /** A reply, unless Play refused one for want of permission this run or not long ago: then null, and it waits. */
  const send = async (id: string, text: string): Promise<{ ok: true; text: string } | { ok: false; error: string } | null> => {
    if (replyBlockedUntil > now || posts >= MAX_POSTS) return null;
    posts++;
    try {
      return { ok: true, text: await postReply(api, id, text) };
    } catch (e) {
      if (setupHint(e)) {
        replyBlockedUntil = now + REPLY_RETRY_MS;
        replyDenied = describe(e);
        return null;
      }
      return { ok: false, error: describe(e) };
    }
  };

  // 1. the replies approved in the panel, written before the week's reviews are looked at, which then see them answered
  const approved = await db.collection(REVIEWS).where("status", "==", "approved").limit(MAX_POSTS).get();
  let posted = 0;
  if (!approved.empty) {
    const done = db.batch();
    let n = 0;
    for (const d of approved.docs) {
      const text = str(d.get("replyText")).trim();
      const res = text ? await send(d.id, clip(text, MAX_REPLY)) : { ok: false as const, error: "Yanıt metni boş" };
      if (!res) continue;
      if (res.ok) posted++;
      done.update(d.ref, res.ok
        ? { status: "replied", reply: res.text, repliedAt: now, error: "", updatedAt: now }
        : { status: "failed", error: res.error, updatedAt: now });
      n++;
    }
    if (n > 0) await done.commit();
  }

  // 2. the week's reviews
  let reviews: PlayReview[];
  try {
    reviews = await listReviews(api);
  } catch (e) {
    if (!setupHint(e)) throw e;
    await db.doc(SUMMARY).set({
      lastRunAt: now, account, autoReply,
      setup: { needed: true, error: describe(e), at: now },
    }, { merge: true });
    logger.warn(`play-reviews: Play refused the service account (${describe(e)}); the panel shows how to set it up`);
    return { fetched: 0, changed: 0, posted, pending: 0, setupNeeded: true };
  }

  const prevKnown = (prev.known && typeof prev.known === "object" ? prev.known : {}) as Record<string, unknown>;
  const changed = reviews.filter((r) => prevKnown[r.id] !== fingerprint(r));
  const existing = changed.length > 0 ? await db.getAll(...changed.map((r) => db.doc(`${REVIEWS}/${r.id}`))) : [];
  const known: Record<string, string> = {};
  for (const r of reviews) if (prevKnown[r.id] === fingerprint(r)) known[r.id] = fingerprint(r);
  const fresh: NewestEntry[] = [];
  let deferred = 0;
  const batch = db.batch();
  let writes = 0;

  for (let i = 0; i < changed.length; i++) {
    const r = changed[i];
    const before = existing[i]?.exists ? (existing[i].data() as Record<string, unknown>) : undefined;
    const plan = decide(r, before, autoReply);
    const doc: Record<string, unknown> = {
      ...reviewFields(r),
      lang: plan.lang, kind: plan.kind, flags: plan.flags, draft: plan.draft, reason: plan.reason,
      updatedAt: now,
    };
    if (plan.autoReply) {
      const res = await send(r.id, plan.autoReply);
      if (!res) {
        deferred++;
        continue; // not remembered: the next run tries again
      }
      if (res.ok) {
        posted++;
        Object.assign(doc, { status: "replied", auto: true, reply: res.text, repliedAt: now, error: "" });
      } else {
        Object.assign(doc, { status: "failed", auto: true, error: res.error });
      }
    } else {
      doc.status = plan.status;
      if (r.replied > 0) Object.assign(doc, { reply: r.reply, repliedAt: r.replied });
      if (plan.status === "pending" && str(before?.status) !== "pending") {
        fresh.push({ id: r.id, stars: r.stars, text: clip(r.text, 140), modified: r.modified });
      }
    }
    if (!before) doc.createdAt = now;
    batch.set(db.doc(`${REVIEWS}/${r.id}`), doc, { merge: true });
    known[r.id] = fingerprint(r);
    if (++writes >= 450) break; // a batch holds 500 writes; the rest waits for the next run (they are not remembered)
  }
  if (writes > 0) await batch.commit();

  // the newest reviews still waiting, for the phone's alert: this run's and the last run's, re-checked
  const candidates = [...fresh, ...((Array.isArray(prev.newest) ? prev.newest : []) as NewestEntry[])]
    .filter((e, i, all) => e && typeof e.id === "string" && all.findIndex((x) => x?.id === e.id) === i)
    .sort((a, b) => num(b.modified) - num(a.modified))
    .slice(0, 6);
  const checked = candidates.length > 0 ? await db.getAll(...candidates.map((e) => db.doc(`${REVIEWS}/${e.id}`))) : [];
  const newest = candidates.filter((_, i) => checked[i]?.get("status") === "pending").slice(0, 3);
  const [pendingCount, failedCount] = await Promise.all([
    db.collection(REVIEWS).where("status", "==", "pending").count().get(),
    db.collection(REVIEWS).where("status", "==", "failed").count().get(),
  ]);
  const pending = pendingCount.data().count;
  await db.doc(SUMMARY).set({
    lastRunAt: now, account, autoReply,
    setup: replyDenied ? { needed: true, replyOnly: true, error: replyDenied, at: now } : null,
    replyBlockedUntil: replyBlockedUntil > now ? replyBlockedUntil : 0,
    replyDenied,
    known,
    week: weekOf(reviews),
    pending,
    failed: failedCount.data().count,
    newest,
    newestAt: fresh.length > 0 ? now : num(prev.newestAt),
    posted,
    deferred,
  });
  logger.info(`play-reviews: ${reviews.length} review(s) this week, ${changed.length} new or changed, ${posted} repl(y/ies) sent, ${pending} waiting`);
  return { fetched: reviews.length, changed: changed.length, posted, pending, setupNeeded: !!replyDenied };
}
