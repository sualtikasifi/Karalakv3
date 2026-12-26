// The KaralakTV welcome (hosting/tv): somebody coming from the videos is met by the show's detective, on every phone and in all four
// languages, and the Google Play button carries where they came from (Play Console: "UTM source" / "UTM campaign"). Everybody else keeps
// the ordinary pages. The site is served with firebase.json's own redirects, rewrites and headers, so those are tested too.
import { webkit, chromium, devices } from "playwright";
import http from "node:http";
import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

const here = path.dirname(fileURLToPath(import.meta.url)), root = path.join(here, "..", "hosting");
const conf = JSON.parse(fs.readFileSync(path.join(here, "..", "firebase.json"), "utf8")).hosting;
const TYPES = { ".html": "text/html", ".js": "text/javascript", ".css": "text/css", ".json": "application/json", ".webp": "image/webp", ".png": "image/png", ".svg": "image/svg+xml", ".woff2": "font/woff2" };
const glob = (g) => new RegExp("^" + g.replace(/[.+^${}\\]/g, "\\$&").replace(/@\(/g, "(").replace(/\*\*\/|\*\*|\*/g, (s) => ({ "**/": "(?:.*/)?", "**": ".*", "*": "[^/]*" }[s])) + "$");
const fileAt = (p) => { const f = path.join(root, p); return f.startsWith(root) && fs.existsSync(f) && fs.statSync(f).isFile() ? f : null; };
const server = http.createServer((req, res) => {
  const u = new URL(req.url, "http://x"), p = decodeURIComponent(u.pathname), go = (to) => { res.writeHead(301, { location: to + u.search }); res.end(); };
  const redirect = conf.redirects.find((r) => glob(r.source).test(p));
  if (redirect) return go(redirect.destination);
  if (!p.endsWith("/") && fileAt(p + "/index.html")) return go(p + "/"); // Firebase Hosting does this for a folder with a page in it
  const rewrite = conf.rewrites.find((r) => glob(r.source).test(p));
  const f = fileAt(p) || fileAt(p + "index.html") || (rewrite && fileAt(rewrite.destination));
  if (!f) { res.writeHead(404); return res.end(); }
  for (const rule of conf.headers) if (glob(rule.source).test(p)) for (const { key, value } of rule.headers) res.setHeader(key, value);
  res.writeHead(200, { "content-type": TYPES[path.extname(f)] || "application/octet-stream" }); fs.createReadStream(f).pipe(res);
}).listen(0);
const origin = `http://127.0.0.1:${server.address().port}`, fake = fs.readFileSync(path.join(here, "fakefb_mod.js"), "utf8"), problems = [];
const fail = (m) => problems.push(m);

// WebKit is what an iPhone runs; where it is not installed Chromium stands in for it. BROWSER_PATH: see bil.test.mjs.
const chrome = await chromium.launch(process.env.BROWSER_PATH ? { executablePath: process.env.BROWSER_PATH, args: ["--no-sandbox"] } : {});
const safari = await webkit.launch().catch(() => chrome);
const android = { userAgent: "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36", viewport: { width: 393, height: 720 }, isMobile: true, hasTouch: true };
const iphone = devices["iPhone 13"], ID = "AbCdEf1234";
const guessLink = { ownerUid: "owner", ownerName: "Ayşe", lang: "tr", salt: "saltsalt0123", hash: "0".repeat(64), pattern: "5", first: "K", strokesJson: JSON.stringify({ v: 1, s: [[100, 100, 900, 100, 900, 900]] }), seconds: 7, createdAt: Date.now(), expiresAt: Date.now() + 864e5 };

/** Opens [url] as [phone] and hands the page to [check]; a phone's language list can be given in [languages]. */
async function visit(name, phone, url, check, { locale = "tr-TR", languages } = {}) {
  const ctx = await (phone === iphone ? safari : chrome).newContext({ ...phone, locale }), page = await ctx.newPage();
  page.on("pageerror", (e) => fail(`${name}: script error: ${e.message}`));
  page.on("console", (m) => { if (/content security policy/i.test(m.text())) fail(`${name}: the page's own security rule refuses something: ${m.text().slice(0, 200)}`); });
  await page.route(/gstatic\.com\/firebasejs/, (r) => r.fulfill({ contentType: "text/javascript", body: fake }));
  await page.addInitScript(([store, l]) => { window.__store = store; if (l) Object.defineProperty(navigator, "languages", { get: () => l }); }, [{ [`guessLinks/${ID}`]: guessLink }, languages]);
  // not until "load": an invite tries the app by itself after 0.3 s, and on a slow machine that cuts the loading short
  try { await page.goto(origin + url, { waitUntil: "domcontentloaded" }); await check(page); } catch (e) { fail(`${name}: ${e.message.split("\n")[0]}`); }
  await ctx.close();
}
const at = (page) => { const u = new URL(page.url()); return u.pathname + u.search; };
const referrer = (href) => new URL(href).searchParams.get("referrer");
const campaign = (source) => `utm_source=${source}&utm_medium=social&utm_campaign=karalaktv`;
const seen = (page) => page.$$eval("a.btn", (all) => all.filter((a) => a.offsetParent).map((a) => a.getAttribute("href")));

// ---- the links in the profiles, the address typed by hand and the ?ref=tv… form: the detective, and the right source on the Play button
await Promise.all([
  ["/tv/tiktok", "tiktok"], ["/tv/instagram", "instagram"], ["/tv/youtube", "youtube"], ["/tv/YouTube/", "youtube"], ["/tv", "yazarak"], ["/TV", "yazarak"],
  ["/?ref=tvtiktok", "tiktok"], ["/?ref=tv", "yazarak"], ["/indir?ref=tv_instagram", "instagram"], ["/download?ref=tvyoutube", "youtube"],
].map(([url, source]) => visit(`Android ${url}`, android, url, async (page) => {
  await page.waitForURL(/\/tv\//, { timeout: 8000 });
  const links = await page.waitForSelector("#store").then(() => seen(page));
  if (links.length !== 1 || !links[0].startsWith("https://play.google.com/store/apps/details?id=com.sualtikasifi.cizimhafiza&referrer=utm_source%3D")) fail(`Android ${url}: expected only the Play button, got ${JSON.stringify(links)}`);
  else if (referrer(links[0]) !== campaign(source)) fail(`Android ${url}: the Play link says "${referrer(links[0])}" instead of "${campaign(source)}"`);
})));

// ---- an iPhone has no app: one button, into the browser game, which does not send it back
for (const url of ["/tv/instagram", "/?ref=tvtiktok"]) await visit(`iPhone ${url}`, iphone, url, async (page) => {
  await page.waitForURL(/\/tv\//, { timeout: 8000 });
  const links = await page.waitForSelector("#play", { state: "visible" }).then(() => seen(page));
  if (links.length !== 1 || links[0] !== "/") fail(`iPhone ${url}: expected only the button to the game, got ${JSON.stringify(links)}`);
  await page.tap("#play"); await page.waitForURL(origin + "/", { timeout: 8000 }); await page.waitForTimeout(600);
  if (at(page) !== "/") fail(`iPhone ${url}: the game sent the phone away to ${at(page)}`);
});

// ---- every language on the smallest and the usual phones: the button is on the first screen, nothing sticks out, a sentence a line
const said = {};
await Promise.all(["tr-TR", "en-US", "pt-BR", "es-MX"].map((locale) => visit(`language ${locale}`, android, "/tv/tiktok", async (page) => {
  for (const [width, height] of [[320, 454], [360, 560], [393, 720], [430, 820]]) {
    await page.setViewportSize({ width, height }); await page.evaluate(() => document.fonts.ready);
    const m = await page.evaluate(() => {
      const box = (q) => document.querySelector(q).getBoundingClientRect(), sub = box(".sub");
      return { lang: document.documentElement.lang, text: document.querySelector("main").innerText, wide: document.documentElement.scrollWidth - innerWidth, below: Math.round(box("#store").bottom - innerHeight),
        lines: [...document.querySelectorAll("h1 span")].map((e) => Math.round(e.getBoundingClientRect().height / parseFloat(getComputedStyle(e).lineHeight))), subOut: sub.left < 0 || sub.right > innerWidth };
    });
    const where = `${locale} ${width}x${height}`;
    if (m.lang !== locale.slice(0, 2)) fail(`${where}: the page is in "${m.lang}"`);
    if (m.wide > 0 || m.subOut) fail(`${where}: the page is wider than the phone`);
    if (m.below > 0) fail(`${where}: the button ends ${m.below}px below the first screen`);
    if (m.lines.some((n) => n !== 1)) fail(`${where}: a sentence of the heading is broken into ${JSON.stringify(m.lines)} lines`);
    said[locale] = m.text;
  }
}, { locale })));
if (new Set(Object.values(said)).size !== 4) fail("two languages say the same thing: a translation is missing");
// the show is in Turkish: a phone set to English that also lists Turkish gets Turkish; a language the game does not speak gets English
await visit("English phone that knows Turkish", android, "/tv/tiktok", async (page) => { if (await page.evaluate(() => document.documentElement.lang) !== "tr") fail("a phone that lists Turkish second did not get Turkish"); }, { locale: "en-US", languages: ["en-US", "tr-TR"] });
await visit("German phone", android, "/tv/tiktok", async (page) => { if (await page.evaluate(() => document.documentElement.lang) !== "en") fail("a German phone did not get English"); }, { locale: "de-DE", languages: ["de-DE"] });

// ---- the "Bil Bakalım" link of a video: his words and his source, the store first; the link's own id still rides along
await visit("Android /b/ID?ref=tvyoutube", android, `/b/${ID}?ref=tvyoutube`, async (page) => {
  await page.waitForSelector("a.btn", { timeout: 8000 });
  const links = await seen(page);
  if (links.length !== 2 || referrer(links[0]) !== `karalak_guess=${ID}&${campaign("youtube")}` || !links[1].startsWith(`intent://guess/${ID}#Intent;`)) fail(`Android video link: wrong buttons ${JSON.stringify(links)}`);
  if (!(await page.textContent(".sub")).includes("Bunu ben çizmişim")) fail("Android video link: the detective does not speak");
});
await visit("iPhone /b/ID?ref=tvyoutube", iphone, `/b/${ID}?ref=tvyoutube`, async (page) => {
  await page.waitForSelector(".paper canvas", { timeout: 8000 });
  if (!(await page.textContent(".sub")).includes("Bunu ben çizmişim")) fail("iPhone video link: the detective does not speak");
  await page.waitForLoadState("load");
  if (!(await page.$eval(".hero", (e) => e.src.endsWith("/tv/head.svg") && e.naturalWidth > 0))) fail("iPhone video link: the detective's picture is not there");
});

// ---- everybody else keeps what they had
await visit("Android /b/ID from a friend", android, `/b/${ID}`, async (page) => {
  await page.waitForSelector("a.btn", { timeout: 8000 });
  const links = await seen(page);
  if (links.length !== 2 || !links[0].startsWith(`intent://guess/${ID}#Intent;`) || referrer(links[1]) !== `karalak_guess=${ID}`) fail(`Android friend's link: wrong buttons ${JSON.stringify(links)}`);
  if (!(await page.getAttribute(".hero", "src")).includes("dog_head")) fail("a friend's link lost the dog");
});
await visit("Android /", android, "/", async (page) => { await page.waitForURL(/\/indir\/$/, { timeout: 8000 }); });
await visit("iPhone /", iphone, "/", async (page) => { await page.waitForTimeout(600); if (at(page) !== "/") fail(`an iPhone opening the game ended on ${at(page)}`); });
for (const [url, expected] of [["/indir/?ref=afis", "karalak_ref=afis"], ["/d/ABC123?ref=tvtiktok", "karalak_join=ABC123"], ["/indir/?t=friend&c=XY12&ref=tvtiktok", "karalak_friend=XY12"]]) await visit(`Android ${url}`, android, url, async (page) => {
  await page.waitForTimeout(500);
  if (/^\/tv/.test(at(page))) fail(`Android ${url}: an invite or an ordinary visitor was sent to the show's page`);
  else if (referrer(await page.getAttribute("#pg-play", "href")) !== expected) fail(`Android ${url}: the Play link changed`);
});

// ---- the show's pictures: a missing one only leaves an empty room (or the dog) behind, so nobody would notice it without this
for (const f of ["scene.svg", "blink.webp", "head.svg", "og.jpg"]) if (!fileAt("/tv/" + f)) fail(`hosting/tv/${f} is missing`);
for (const phone of [android, iphone]) await visit("the detective", phone, "/tv/tiktok", async (page) => {
  await page.waitForLoadState("load");
  if (!(await page.$(".scene image"))) fail("the detective's picture did not load"); // the page takes it out when it fails
});

await chrome.close(); if (safari !== chrome) await safari.close(); server.close();
if (problems.length) { console.log("FAIL\n" + problems.map((p) => " - " + p).join("\n")); process.exit(1); }
console.log("tv: all passed");
process.exit(0);
