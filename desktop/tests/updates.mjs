// Runs the shared update check cases (core/updates/versions.json) against shared/Updates.js.
//
//   node desktop/tests/updates.mjs
import { readFileSync } from "node:fs"
import { dirname, resolve } from "node:path"
import { fileURLToPath } from "node:url"

const here = dirname(fileURLToPath(import.meta.url))
// Updates.js is a QML library: drop the ".pragma"/".import" lines, the rest is plain JavaScript
const src = readFileSync(resolve(here, "../shared/Updates.js"), "utf8")
    .split("\n").filter(l => !/^\.(pragma|import)\b/.test(l)).join("\n")
const U = new Function(src + "\nreturn { parseVersion, compareVersions, parseTag, pickUpdate, checksumOf, PREFIX }")()
const cases = JSON.parse(readFileSync(resolve(here, "../../core/updates/versions.json"), "utf8"))

let failed = 0, run = 0
const check = (ok, what) => { run++; if (!ok) { failed++; console.log("FAIL", what) } }
for (const c of cases.compare)
    check(U.compareVersions(U.parseVersion(c.a), U.parseVersion(c.b)) === c.result, `compare ${c.a} ${c.b}`)
for (const c of cases.parse) {
    const t = U.parseTag(c.tag, c.prefix)
    check(c.version === null ? t === null : t !== null && t.version.join(".") === c.version && t.nightly === c.nightly,
          `parse ${c.tag}`)
}
for (const c of cases.pick) {
    const r = U.pickUpdate(c.releases, c.prefix, c.current, c.nightly)
    check((r ? r.tag_name : null) === c.update, `pick: ${c.name}`)
}
for (const c of cases.checksum)
    check(U.checksumOf(c.sums, c.file) === c.sha256, `checksum: ${c.name}`)
check(U.PREFIX === "desktop-v", "the desktop app reads desktop-v tags")
console.log(`${run - failed}/${run} update check cases pass`)
process.exit(failed ? 1 : 0)
