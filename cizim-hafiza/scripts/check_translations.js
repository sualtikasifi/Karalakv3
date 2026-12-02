// Fails if a string of the English resources is missing from the Turkish, Portuguese or Spanish ones
// (a missing one silently falls back to English in the app). Run: node scripts/check_translations.js
const fs = require("fs"), path = require("path");
const res = path.join(__dirname, "..", "app/src/main/res");
const keys = (dir) => {
  const s = fs.readFileSync(path.join(res, dir, "strings.xml"), "utf8"), out = new Set();
  for (const m of s.matchAll(/<(?:string|string-array|plurals) name="([^"]+)"([^>]*)>/g)) if (!/translatable="false"/.test(m[2])) out.add(m[1]);
  return out;
};
const en = keys("values");
let bad = 0;
for (const l of ["tr", "pt", "es"]) {
  const have = keys("values-" + l), miss = [...en].filter((k) => !have.has(k));
  if (miss.length) { bad += miss.length; console.log(`${l}: ${miss.length} missing: ${miss.slice(0, 15).join(", ")}${miss.length > 15 ? " ..." : ""}`); }
}
if (bad) { console.error(`::error::${bad} string(s) missing a translation`); process.exit(1); }
console.log("all translations present");
