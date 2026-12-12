// Web ads (hosting/oyna/ads.js) on an iPhone size, with a pretend publisher id and a stand-in for Google's tag that plays every
// ad at once: the home tiles pay only for a watched ad and then wait, "no ad" says so and pays nothing, a player under 13 gets no
// ad code at all, and the end-of-game ad plays on the way out of the result screen when one is due (never during the game).
// WebKit as in CI; ADS_BROWSER=chromium runs it where only Chromium is installed.
import { webkit, chromium, devices } from "playwright";
import http from "node:http";
import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

const here = path.dirname(fileURLToPath(import.meta.url)), root = path.join(here, "..", "hosting");
const TYPES = { ".html": "text/html", ".js": "text/javascript", ".css": "text/css", ".json": "application/json", ".webp": "image/webp", ".png": "image/png", ".ttf": "font/ttf", ".woff2": "font/woff2", ".m4a": "audio/mp4", ".mp4": "video/mp4" };
const server = http.createServer((req, res) => {
  let p = decodeURIComponent(new URL(req.url, "http://x").pathname); if (p === "/" || p === "/oyna" || p === "/oyna/") p = "/oyna/index.html";
  const f = path.join(root, p); if (!f.startsWith(root) || !fs.existsSync(f) || fs.statSync(f).isDirectory()) { res.writeHead(404); return res.end(); }
  res.writeHead(200, { "content-type": TYPES[path.extname(f)] || "application/octet-stream" }); fs.createReadStream(f).pipe(res);
}).listen(0);
const base = `http://127.0.0.1:${server.address().port}/oyna/`, fake = fs.readFileSync(path.join(here, "fakefb_mod.js"), "utf8"), problems = [];
const engine = process.env.ADS_BROWSER === "chromium" ? chromium : webkit;

const adsSrc = fs.readFileSync(path.join(root, "oyna", "ads.js"), "utf8");
if (!/export const AD_CLIENT = "[^"]*";/.test(adsSrc)) throw new Error("ads.js: AD_CLIENT line not found");
const adsWithId = adsSrc.replace(/export const AD_CLIENT = "[^"]*";/, 'export const AD_CLIENT = "ca-pub-0000000000000000";');
// Google's tag, as far as the game sees it: adConfig answers onReady, adBreak plays at once and reports as window.__adMode says.
const fakeTag = `(function () {
  var q = window.adsbygoogle || [];
  function run(o) {
    if (!o.type) { if (o.onReady) setTimeout(o.onReady, 10); return; }
    (window.__adBreaks = window.__adBreaks || []).push(o.type + ":" + o.name);
    var m = window.__adMode || "viewed";
    if (m === "none") { setTimeout(function () { o.adBreakDone && o.adBreakDone({ breakStatus: "notReady" }); }, 10); return; }
    var show = function () {
      o.beforeAd && o.beforeAd();
      setTimeout(function () {
        if (m === "viewed" && o.adViewed) o.adViewed(); if (m === "dismissed" && o.adDismissed) o.adDismissed();
        o.afterAd && o.afterAd(); o.adBreakDone && o.adBreakDone({ breakStatus: o.type === "reward" ? m : "viewed" });
      }, 60);
    };
    if (o.type === "reward") o.beforeReward(show); else show();
  }
  window.adsbygoogle = { push: run }; q.forEach(run);
})();`;
const veteran = { nick: "Test", xp: 3000, gold: 500, tutorialDone: true, login: { streak: 1, last: 99999 } };

async function session(name, { birthYear = 1990, adState = null } = {}, fn) {
  const browser = await engine.launch(), ctx = await browser.newContext({ ...devices["iPhone 13"], locale: "tr-TR" }), page = await ctx.newPage();
  let step = "start", tagLoads = 0;
  page.on("pageerror", (e) => problems.push(`${name} (${step}): script error: ${e.message}`));
  await page.route(/gstatic\.com\/firebasejs/, (r) => r.fulfill({ contentType: "text/javascript", body: fake }));
  await page.route(/\/oyna\/ads\.js$/, (r) => r.fulfill({ contentType: "text/javascript", body: adsWithId }));
  await page.route(/pagead2\.googlesyndication\.com/, (r) => { tagLoads++; r.fulfill({ contentType: "text/javascript", body: fakeTag }); });
  await page.addInitScript(({ s, y, a }) => {
    if (!localStorage.getItem("player")) localStorage.setItem("player", JSON.stringify(s));
    if (!localStorage.getItem("legal")) localStorage.setItem("legal", JSON.stringify({ y, t: 1 }));
    if (a && !localStorage.getItem("karalak_ads")) localStorage.setItem("karalak_ads", JSON.stringify(a));
  }, { s: veteran, y: birthYear, a: adState });
  const S = (s) => { step = s; };
  const P = () => page.evaluate(() => JSON.parse(localStorage.getItem("player")));
  const until = (id, ms = 12000) => page.waitForFunction((i) => window.__karalak.current() === i, id, { timeout: ms });
  const check = (ok, what) => { if (!ok) problems.push(`${name} (${step}): ${what}`); };
  try {
    await page.goto(base); await page.waitForFunction(() => !document.getElementById("splash"), null, { timeout: 20000 });
    await page.waitForTimeout(3500); // initAds runs 2.5 s after the start
    await fn({ page, S, P, until, check, tagLoads: () => tagLoads });
  } catch (e) { problems.push(`${name} (${step}): ${e.message.split("\n")[0]}`); }
  await browser.close();
}
const scribble = async (page) => { const b = await page.locator("#pad").boundingBox(); if (!b) return; await page.mouse.move(b.x + 40, b.y + 60); await page.mouse.down(); await page.mouse.move(b.x + b.width / 2, b.y + b.height / 2, { steps: 6 }); await page.mouse.move(b.x + 60, b.y + b.height - 50, { steps: 6 }); await page.mouse.up(); };

await session("home tiles", {}, async ({ page, S, P, check, tagLoads }) => {
  S("tag"); check(tagLoads() === 1, `Google's tag loaded ${tagLoads()} times, expected once`);
  S("gold tile offers an ad"); check((await page.textContent("#h-soon-gold")) === "Reklam izle", `gold tile says "${await page.textContent("#h-soon-gold")}"`);
  S("no ad: nothing paid");
  await page.evaluate(() => { window.__adMode = "none"; }); await page.tap("#h-veil-gold", { force: true }); await page.waitForTimeout(400);
  check((await P()).gold === 500, `gold ${(await P()).gold} after an ad that never came`);
  check(await page.isVisible("#ad-toast"), "no 'no ad right now' note");
  S("closed early: nothing paid");
  await page.evaluate(() => { window.__adMode = "dismissed"; }); await page.tap("#h-veil-gold", { force: true }); await page.waitForTimeout(400);
  check((await P()).gold === 500, `gold ${(await P()).gold} after a skipped ad`);
  S("watched: +500 and the wait starts");
  await page.evaluate(() => { window.__adMode = "viewed"; }); await page.tap("#h-veil-gold", { force: true }); await page.waitForTimeout(400);
  check((await P()).gold === 1000, `gold ${(await P()).gold} after a watched ad, expected 1000`);
  check(/^\d\d:\d\d:\d\d$/.test(await page.textContent("#h-soon-gold")), `gold tile shows "${await page.textContent("#h-soon-gold")}" instead of the wait`);
  S("tapping while it waits shows no ad"); const n0 = await page.evaluate(() => (window.__adBreaks || []).length);
  await page.tap("#h-veil-gold", { force: true }); await page.waitForTimeout(300);
  check((await page.evaluate(() => (window.__adBreaks || []).length)) === n0, "an ad was asked for while the tile waits");
  S("free chest"); const g0 = (await P()).gold; await page.tap("#h-veil-chest", { force: true }); await page.waitForTimeout(800);
  check((await P()).adChestNext > Date.now(), "the free chest did not start its wait"); check((await P()).gold > g0, "the free chest paid no gold");
});

await session("under 13", { birthYear: new Date().getFullYear() - 9 }, async ({ page, S, check, tagLoads }) => {
  S("no ad code"); check(tagLoads() === 0, "Google's tag loaded for a child");
  check((await page.textContent("#h-soon-gold")) === "Uygulamada", `gold tile says "${await page.textContent("#h-soon-gold")}" for a child`);
});

await session("end-of-game ad", { adState: { games: 5 } }, async ({ page, S, until, check }) => {
  S("daily challenge"); await page.tap("#h-dplay", { force: true }); await until("draw", 8000);
  for (let i = 0; i < 5; i++) { await scribble(page); await page.tap("#d-next"); await page.waitForTimeout(150); }
  await until("guess", 12000); for (let i = 0; i < 5; i++) { await page.fill("#g-input", "q"); await page.tap("#g-ok", { force: true }); await page.waitForTimeout(1400); }
  await until("res2", 12000);
  check(!(await page.evaluate(() => (window.__adBreaks || []).length)), "an ad played before the result was left");
  S("leave the result"); await page.tap(".rs-art").catch(() => {}); await until("home", 6000);
  check((await page.evaluate(() => window.__adBreaks || [])).includes("next:web_interstitial_result"), "no end-of-game ad on the sixth game");
});

server.close();
if (problems.length) { console.error("\nAD PROBLEMS:\n" + problems.map((p) => " - " + p).join("\n")); process.exit(1); }
console.log("OK: web ads (home tiles, no ad, under 13, end-of-game ad).");
