# Update check

How every client finds out that a newer version is out. The desktop app (tray app and Plasma widget) and the Android app
follow the same rules, checked by the shared cases in [versions.json](versions.json). The reference implementation is
[reference.mjs](reference.mjs) (`node reference.mjs` runs all cases).

## The request

One unauthenticated request to the public GitHub API:

```
GET https://api.github.com/repos/mrkuko/ChaosNoteViewer/releases?per_page=50
Accept: application/vnd.github+json
User-Agent: ChaosNoteViewer
```

Nothing else is sent: no account, no note data, no device id. GitHub sees the IP address and the user agent. Without a
token GitHub allows 60 requests an hour per IP address, far more than a check a day needs.

## When

- At app start, when the last successful check is more than 24 hours old. A client that keeps running (the tray app,
  the widget) checks again every 24 hours.
- Only when "Check for updates" is on (default on). "Include nightly builds" is off by default. Both are settings of
  the device, not synced.
- A failed request (offline, rate limit, an answer that is not a list) is ignored silently and tried again at the next
  start or after an hour. Its time is not stored as the last check.

## Which release

Each product has its own tags in the one repository: `desktop-v` for the tray app and the widget, `android-v` for
Android. From the list a client takes the releases that:

1. are not drafts (`"draft": false`),
2. have a tag with its own prefix followed by `X.Y.Z` (an optional suffix like `-alpha` after it is ignored for the
   comparison, anything else makes the tag not count),
3. are full releases (`Z` is 0) or, with "Include nightly builds" on, also nightly builds (`Z` greater than 0).
   This is the same rule the release workflows use. The `prerelease` flag is not read.

Of these, the one with the highest version wins. It is an update when it is higher than the running version.
Versions compare number by number: `0.10.0` is higher than `0.9.0`. A running version that is not `X.Y.Z` never
gets an update.

## What a client shows and downloads

The notice links to the release page (`html_url` of the release). A client that installs updates itself downloads the
file for its own kind of installation from `assets` (by name, `browser_download_url`) and `SHA256SUMS` from the same
release. The file's SHA-256 must equal its line in `SHA256SUMS` (64 hex digits, a space, a space or `*`, the exact file
name, as `sha256sum` writes it), otherwise the download is thrown away and nothing is installed.

| Installed as | Asset name |
|---|---|
| Debian/Ubuntu package | `chaosnoteviewer_VERSION_amd64.deb`, `chaosnoteviewer_VERSION_arm64.deb` |
| Fedora package | `chaosnoteviewer-VERSION-1.x86_64.rpm`, `chaosnoteviewer-VERSION-1.aarch64.rpm` |
| Arch package | `chaosnoteviewer-VERSION-1-x86_64.pkg.tar.zst`, `chaosnoteviewer-VERSION-1-aarch64.pkg.tar.zst` |
| AppImage | `ChaosNoteViewer-VERSION-linux-x86_64.AppImage`, `ChaosNoteViewer-VERSION-linux-aarch64.AppImage` |
| Windows installer | `ChaosNoteViewer-VERSION-windows-x64.msi` |
| Portable tar.gz or zip, built from source, Plasma widget from a `.plasmoid` | none, the notice only |
| Android | none, the notice only (the release page has the `.apk`) |

`VERSION` is the tag without its prefix. The release workflows check that every one of these files is there before a
release is made.
