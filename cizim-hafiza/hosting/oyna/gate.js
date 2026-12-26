// The browser game is for iPhones and iPads only. An Android phone goes straight to the Play Store and everyone else to the download
// page: the game's income is the ads inside the Android app, so it is the app that has to be played there. Loaded first, as a plain script.
(function () {
  // from the KaralakTV videos (?ref=tv...): on every device the show's detective says hello first, and his button leads on
  if (/[?&]ref=tv/i.test(location.search)) { location.replace("/tv/" + location.search); return; }
  var ua = navigator.userAgent || "";
  var ios = /iPhone|iPad|iPod/i.test(ua) || (navigator.platform === "MacIntel" && navigator.maxTouchPoints > 1);
  // A door for testing the browser game on another phone: opening the game or the download page with ?webtest=1 lets this browser in (it
  // is remembered), ?webtest=0 shuts it again. Nothing on the site links to it, so everybody else still lands on the download page.
  var test = false;
  try {
    var m = /[?&]webtest=([01])(&|$)/.exec(location.search);
    if (m) localStorage.setItem("karalak_webtest", m[1]);
    test = localStorage.getItem("karalak_webtest") === "1";
  } catch (e) { test = /[?&]webtest=1(&|$)/.test(location.search); }
  if (ios || test) return;
  var page = "/indir" + location.search;
  // search and link-preview robots also name Android: they are kept on the site, or karalak.com would read as a Play Store address
  if (!/Android/i.test(ua) || /bot|crawl|spider|facebookexternalhit/i.test(ua)) { location.replace(page); return; }
  // the same referrer the download page passes on (?ref=CODE), so an invite is still recognised after the install
  var ref = (/[?&]ref=([0-9A-Za-z]{1,16})/.exec(location.search) || [])[1];
  var query = "id=com.sualtikasifi.cizimhafiza" + (ref ? "&referrer=" + encodeURIComponent("karalak_ref=" + ref) : "");
  var web = "https://play.google.com/store/apps/details?" + query;
  location.href = "intent://details?" + query + "#Intent;scheme=market;package=com.android.vending;S.browser_fallback_url=" + encodeURIComponent(web) + ";end";
  // a browser that will not open the store by itself is left with the download page and its button, not an empty screen
  setTimeout(function () { location.replace(page); }, 1500);
})();
