# Karalak (cizim-hafiza)

Turkish drawing/guessing game: Android app + web game (`cizim-hafiza/hosting/oyna`) + Firebase + a Cloudflare worker. Docs are in Turkish; keep user-facing texts in all four languages (tr, en, pt, es).

## Rules
- Texts live in Android `strings.xml` (every key needs tr, en, pt, es: `node scripts/check_translations.js`). The web files are generated from them: after changing texts, run in `cizim-hafiza`: `node scripts/gen_web_strings.js`, `gen_web_runes.js`, `gen_web_langs.js`, `gen_web_namefilter.js` and commit the result (CI fails otherwise). `hosting/oyna/words_*.json` are copies of the app's word files.
- Never edit versionCode/versionName by hand: the "Release bundle" workflow bumps them.
- Firebase stays on the Spark plan: Cloud Functions are not deployed. Scheduled jobs run from GitHub Actions cron (UTC; Istanbul = UTC+3) or the Cloudflare worker. Do not schedule cron at minute 0.
- `firestore.rules` is deployed from CI only; change it in the repo, never the console.

## Commands (from `cizim-hafiza`)
- Android unit tests: `./gradlew :app:testDebugUnitTest`
- Functions tests: `cd functions && npm test`
- Rules tests (needs Java): `cd rules-tests && npm test`
- Worker tests: `cd worker/duel-push && npm test`
- Web (iPhone) tests: `cd web-tests && npm test`
See `docs/web-parity.md` for keeping web and Android in step.
