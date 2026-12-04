// Reference implementation of the update check rules in README.md, and the runner of the shared cases.
//
//   node reference.mjs        runs every case of versions.json, exits with 1 when one fails
//
// The clients do not import this file: they implement the same few functions in their own language and run the same
// cases (desktop/shared/Updates.js, android .../UpdateCheck.kt).
import { readFileSync } from "node:fs"
import { dirname, resolve } from "node:path"
import { fileURLToPath } from "node:url"

// "1.2.3" -> [1, 2, 3], anything else -> null
export function parseVersion(text) {
    const m = /^(\d+)\.(\d+)\.(\d+)$/.exec(text)
    return m ? [Number(m[1]), Number(m[2]), Number(m[3])] : null
}

// -1, 0 or 1, number by number
export function compareVersions(a, b) {
    for (let i = 0; i < 3; i++)
        if (a[i] !== b[i]) return a[i] < b[i] ? -1 : 1
    return 0
}

// "desktop-v0.4.1-alpha" with prefix "desktop-v" -> { version: [0, 4, 1], nightly: true }, other tags -> null
export function parseTag(tag, prefix) {
    if (typeof tag !== "string" || !tag.startsWith(prefix)) return null
    const m = /^(\d+)\.(\d+)\.(\d+)(-[0-9A-Za-z.-]+)?$/.exec(tag.slice(prefix.length))
    if (!m) return null
    const version = [Number(m[1]), Number(m[2]), Number(m[3])]
    return { version, nightly: version[2] !== 0 }
}

// the release to offer (an element of `releases`, the GitHub API list) or null
export function pickUpdate(releases, prefix, current, nightly) {
    const running = parseVersion(current)
    if (!running || !Array.isArray(releases)) return null
    let best = null, bestVersion = null
    for (const r of releases) {
        if (!r || r.draft !== false) continue
        const t = parseTag(r.tag_name, prefix)
        if (!t || (t.nightly && !nightly)) continue
        if (!bestVersion || compareVersions(t.version, bestVersion) > 0) { best = r; bestVersion = t.version }
    }
    return best && compareVersions(bestVersion, running) > 0 ? best : null
}

// the SHA-256 (lower case hex) of `file` in a SHA256SUMS text, or null
export function checksumOf(sums, file) {
    for (const line of String(sums).split("\n")) {
        const m = /^([0-9A-Fa-f]{64}) [ *](.+?)\r?$/.exec(line)
        if (m && m[2] === file) return m[1].toLowerCase()
    }
    return null
}

if (import.meta.url === `file://${process.argv[1]}`) {
    const cases = JSON.parse(readFileSync(resolve(dirname(fileURLToPath(import.meta.url)), "versions.json"), "utf8"))
    let failed = 0, run = 0
    const check = (ok, what) => { run++; if (!ok) { failed++; console.log("FAIL", what) } }
    for (const c of cases.compare)
        check(compareVersions(parseVersion(c.a), parseVersion(c.b)) === c.result, `compare ${c.a} ${c.b}`)
    for (const c of cases.parse) {
        const t = parseTag(c.tag, c.prefix)
        const ok = c.version === null ? t === null
            : t !== null && t.version.join(".") === c.version && t.nightly === c.nightly
        check(ok, `parse ${c.tag}`)
    }
    for (const c of cases.pick) {
        const r = pickUpdate(c.releases, c.prefix, c.current, c.nightly)
        check((r ? r.tag_name : null) === c.update, `pick: ${c.name}`)
    }
    for (const c of cases.checksum)
        check(checksumOf(c.sums, c.file) === c.sha256, `checksum: ${c.name}`)
    console.log(`${run - failed}/${run} cases pass`)
    process.exit(failed ? 1 : 0)
}
