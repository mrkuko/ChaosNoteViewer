.pragma library

// Is there a newer release? The rules are core/updates/README.md, the same for every client, checked by the shared
// cases in core/updates/versions.json (desktop/tests/updates.mjs runs them against this file).
// One unauthenticated request to the public GitHub API, nothing else is sent.

var RELEASES_URL = "https://api.github.com/repos/mrkuko/ChaosNoteViewer/releases?per_page=50"
var PREFIX = "desktop-v"
var DAY = 24 * 60 * 60 * 1000

// "1.2.3" -> [1, 2, 3], anything else -> null
function parseVersion(text) {
    var m = /^(\d+)\.(\d+)\.(\d+)$/.exec(text)
    return m ? [Number(m[1]), Number(m[2]), Number(m[3])] : null
}

// -1, 0 or 1, number by number
function compareVersions(a, b) {
    for (var i = 0; i < 3; i++)
        if (a[i] !== b[i])
            return a[i] < b[i] ? -1 : 1
    return 0
}

// "desktop-v0.4.1-alpha" -> { version: [0, 4, 1], nightly: true }, a tag of another product or form -> null
function parseTag(tag, prefix) {
    if (typeof tag !== "string" || tag.indexOf(prefix) !== 0)
        return null
    var m = /^(\d+)\.(\d+)\.(\d+)(-[0-9A-Za-z.-]+)?$/.exec(tag.slice(prefix.length))
    if (!m)
        return null
    var version = [Number(m[1]), Number(m[2]), Number(m[3])]
    return { version: version, nightly: version[2] !== 0 }
}

// the release to offer (an element of the GitHub list) or null
function pickUpdate(releases, prefix, current, nightly) {
    var running = parseVersion(current)
    if (!running || !Array.isArray(releases))
        return null
    var best = null, bestVersion = null
    for (var i = 0; i < releases.length; i++) {
        var r = releases[i]
        if (!r || r.draft !== false)
            continue
        var t = parseTag(r.tag_name, prefix)
        if (!t || (t.nightly && !nightly))
            continue
        if (!bestVersion || compareVersions(t.version, bestVersion) > 0) {
            best = r
            bestVersion = t.version
        }
    }
    return best && compareVersions(bestVersion, running) > 0 ? best : null
}

// the SHA-256 (lower case hex) of `file` in a SHA256SUMS text, or null
function checksumOf(sums, file) {
    var lines = String(sums).split("\n")
    for (var i = 0; i < lines.length; i++) {
        var m = /^([0-9A-Fa-f]{64}) [ *](.+?)\r?$/.exec(lines[i])
        if (m && m[2] === file)
            return m[1].toLowerCase()
    }
    return null
}

// Asks GitHub. done(error, update): error is null when the answer was a list of releases, update is then
// { tag, version, url, assets } of the release to offer, or null when this version is the newest.
function check(current, nightly, done) {
    var xhr = new XMLHttpRequest()
    xhr.timeout = 20000
    xhr.onreadystatechange = function () {
        if (xhr.readyState !== XMLHttpRequest.DONE)
            return
        var list = null
        try { list = JSON.parse(xhr.responseText) } catch (e) { }
        if (xhr.status !== 200 || !Array.isArray(list)) {
            done({ code: xhr.status === 0 ? "NETWORK" : "HTTP_" + xhr.status, message: "Could not check for updates." }, null)
            return
        }
        var r = pickUpdate(list, PREFIX, current, nightly)
        done(null, r === null ? null : {
            tag: r.tag_name,
            version: r.tag_name.slice(PREFIX.length),
            url: String(r.html_url || ""),
            assets: (r.assets || []).map(function (a) { return { name: a.name, url: a.browser_download_url } })
        })
    }
    xhr.open("GET", RELEASES_URL)
    xhr.setRequestHeader("Accept", "application/vnd.github+json")
    xhr.send()
}
