# Desktop client (Linux + Windows)

Qt 6 / QML + C++ 17 tray app. Built with CMake.

## Build and run

Linux:

```
cmake -S . -B build
cmake --build build
./build/chaosnoteviewer
```

Requires Qt 6.5+ (Quick, QuickControls2) and Python 3 for `generate.py`, which CMake runs.

Windows (installs Python, CMake, Ninja, MSVC Build Tools via winget and Qt via aqtinstall, then builds
into `dist\`; re-runnable):

```
powershell -ExecutionPolicy Bypass -File .\build-windows.ps1
```

## Plasma widget

```
./install.sh
```

Installs or upgrades `plasmoid/`. It first copies the shared SQL migrations from
`../core/storage/migrations/` into `plasmoid/contents/ui/Migrations.js` (generated, not committed),
because the widget cannot read `core/` at runtime. Run it again after every change in
`core/storage/migrations/`. If the widget does not refresh: `systemctl --user restart plasma-plasmashell.service` (not `plasmashell --replace &`, that ties your panel to the terminal).

### Sign-in (Firebase)

The app works without an account. To sign in and sync, give it your own Firebase project: the **Web API key** and the
**Project ID** (Firebase console, Project settings, General). The project needs Email/Password sign-in enabled and a
Firestore database with the rules from `../core/firebase/firestore.rules`. On first open the app asks for both
(Settings, Firebase project, with an Edit button afterwards); they are kept in the local database. The Project ID field
starts as `chaosnoteviewer`, the author's own project: replace it with yours. Changing the project signs you out and the
notes of this device go up to the new project again.

**Adding another device:** Settings, Show setup code shows a QR code with the whole setup: the Firebase project (Web API
key, Project ID) and the encryption key, in the form `chaosnote:setup?v=1&p=<project id>&a=<api key>&k=<key>`. The phone
app scans it. On another computer, use Copy setup code and paste it into the Web API key field. The sign-in is never part
of it, the new device still signs in with your email and password.

Alternatively, a key can be built in as the default, and it is not committed:

```
cp firebase.local.example.json firebase.local.json     # then paste the apiKey (and your projectId) into it
./install.sh
```

`install.sh` writes it, with the project id (`projectId` in that file, otherwise the one in
`../core/firebase/.firebaserc`), into `plasmoid/contents/ui/FirebaseConfig.js` (generated, not committed). Set
`"emulator": true` in `firebase.local.json` to use the local Auth emulator (`npm run emulators` in `core/firebase`) instead.

The first account that signs in owns the notes on that device. Signing out keeps the notes,
and only that account can sign in on the device again. The refresh token that keeps you signed in
is stored in the local database without encryption.

### Sync and encryption

Once signed in (and the email is verified) the widget syncs with Firestore: changes are pushed a
couple of seconds after they happen, remote changes are pulled every 30 s while the widget is open
and every 5 min otherwise (slower while offline). Notes are encrypted on the device with
ChaCha20-Poly1305 (`Crypto.js`) before they are uploaded.

- **Key:** the first device creates a random key and shows it. Save it: it is needed to add another
  device and cannot be recovered. Settings, Account shows or copies it again at any time (Show key), or
  shows it inside the setup QR code for a phone's camera (Show setup code). It is stored in the local database, next to the notes it
  protects the cloud copy of.
- **Lost the key:** Settings, Reset key deletes everything in the cloud, creates a new key and uploads
  this device's notes again. Other devices are asked for the new key.
- **Deleting** removes the note from the cloud for real, the local copy goes once the server confirmed.
  A device that still has a note deleted elsewhere shows it with a red dot: upload it again or delete it.

### Update check

Once a day the app and the widget ask GitHub whether a newer `desktop-v` release is out (`shared/Updates.js`, rules in
`core/updates/README.md`). Only that request is sent, nothing about the user or the notes. A newer version shows
"Version X is available" above the footer with a link to the release, "Later" hides it until the next version.
Settings, Updates turns the check off, includes nightly builds or checks right away. `node tests/updates.mjs` runs
the shared cases of `core/updates/versions.json` against `Updates.js`.

The tray app installs the update itself when it came as a Linux package or an AppImage (`src/Updater.cpp`). How a copy
was installed is written into `install-kind` next to the program when it is packaged (`deb`, `rpm`, `arch` by
`packaging/build-packages.sh`, `appimage` by the release workflow). The portable `tar.gz` and builds from source have
no such file and only link to the release. A copy that can update itself downloads the new file in the background and
checks it against the release's `SHA256SUMS`, then offers "Update". The app freezes while it installs: a package goes
through `pkexec` and the system's package tool (`apt-get`, `dnf`, `pacman`), an AppImage swaps its file in one step.
"Click to restart" starts the new version. A package also updates the Plasma widget, which Plasma loads after it
restarts (the app offers "Restart Plasma"). The widget itself only shows the notice with the link.

On Windows the MSI writes `install-kind` too (`msi`, by `packaging/windows/make-msi.ps1`). Windows can't replace a
running program, so "Install and restart" quits the app, a hidden PowerShell runs the new installer (`msiexec /passive`,
per user, no administrator rights) and starts the app again. The portable zip only links to the release.

`tests/updater` is a small driver around `src/Updater.cpp` that offers a version from a folder of release files and
installs it like the app. `.github/workflows/test-windows-update.yml` uses it on a Windows runner: install 0.0.1,
start the app, update to 0.0.2, refuse a damaged download, uninstall. It runs when a tag `test-windows-<anything>` is
pushed and publishes nothing. On Linux the same driver was run in Docker containers (Ubuntu, Fedora, Arch) against
the real packages of a release.

### Code layout: one app, two launchers

All app logic is written once, in `shared/`: `AppController.qml` (notes, account, encryption key, sync, as
one non-visual QML item), `NoteStore.js`, `Auth.js`, `Sync.js`, `KeyFlow.js`, `Crypto.js`, `QrCode.js` with `QrImage.qml`. Two launchers
use it:

| | Plasma widget (`plasmoid/`) | Tray app (`src/`, `qml/`, CMake) |
|---|---|---|
| gets the shared files by | `install.sh` copies them into the package | CMake lists them in the QML module |
| UI | `plasmoid/contents/ui/main.qml` (Plasma, Kirigami) | `qml/` (Qt Quick Controls, Basic style, dark theme in `Theme.qml`; the same screens as the widget, logic through `TrayController`) |
| secure random bytes | `/dev/urandom` through Plasma's executable engine | `SecureRandom` (C++), the OS generator via `QRandomGenerator::system()`: `BCryptGenRandom` on Windows, `getrandom` on Linux |

`shared/Migrations.js` and `shared/FirebaseConfig.js` are generated by `generate.sh` (run by both
`install.sh` and CMake) and not committed. QML has no secure random numbers, so every launcher gives
`AppController` an `entropy(n, callback)` function; nothing else in the shared code depends on the platform.

## Releasing

A release is a tag on the `desktop` branch; the workflow `.github/workflows/release-desktop.yml` builds the files and
attaches them to a GitHub release.

| Tag | Release |
|---|---|
| `desktop-vX.Y.0` | full release, created as a draft |
| `desktop-vX.Y.Z`, Z > 0 | nightly build, published at once as a pre-release |

What it builds:
- the Windows tray app as an installer (`ChaosNoteViewer-VERSION-windows-x64.msi`, for the current user, no administrator
  rights, made by `packaging/windows/make-msi.ps1` with WiX 5) and as a portable zip (`ChaosNoteViewer-VERSION-windows-x64.zip`),
  both the .exe with the Qt libraries
- the Linux tray app for x86_64 and ARM64 (Qt inside), each as an AppImage (`ChaosNoteViewer-VERSION-linux-x86_64.AppImage`),
  a portable archive (`ChaosNoteViewer-VERSION-linux-x86_64.tar.gz`) and `.deb`, `.rpm` and Arch packages that install the
  tray app and the widget together (`chaosnoteviewer_VERSION_amd64.deb` ...)
- the Plasma widget as one installable file (`ChaosNoteViewer-plasmoid-VERSION.plasmoid`)
- `SHA256SUMS`

Nothing is signed and no Firebase key is built in: every user enters their own project in the app. No repository secrets
are needed. The release job stops when one of these files is missing.

Release notes are written from the commit messages (`feat(scope): ...`, `fix: ...`) by
`.github/scripts/release-notes-desktop.sh`.

The version is kept in `CMakeLists.txt` (`project(... VERSION x.y.z)`) and in `plasmoid/metadata.json` (`"Version"`),
both the same. The app and the widget show it in Settings. Before tagging, bump both in one commit
(`chore: release desktop vX.Y.Z`). The workflow stops before building anything when the tag does not match them, and
`sh packaging/check-version.sh X.Y.Z` runs the same check locally. To try a changed pipeline, push a nightly tag: a broken
one is deleted together with its tag and made again. (The "Run workflow" button is not offered, GitHub shows it only for
workflows on the default branch.)

The widget package can also be made locally: `sh packaging/make-plasmoid.sh 0.2.0 dist`, then
`kpackagetool6 -t Plasma/Applet -i dist/ChaosNoteViewer-plasmoid-0.2.0.plasmoid` (`-u` to upgrade). It never contains
the key of your own `firebase.local.json`.

The Linux packages can be made locally as well. They need the Qt the app is built with, `linuxdeploy` and
`linuxdeploy-plugin-qt` on PATH, and `nfpm` (or Docker). From `desktop/`:

```sh
cmake -S . -B build -G Ninja -DCMAKE_BUILD_TYPE=Release && cmake --build build
QMAKE=/path/to/qt/bin/qmake sh packaging/make-appdir.sh build AppDir
sh packaging/make-tarball.sh 0.2.0 x86_64 AppDir dist
sh packaging/make-plasmoid.sh 0.2.0 dist
sh packaging/build-packages.sh 0.2.0 x86_64 dist/ChaosNoteViewer-0.2.0-linux-x86_64.tar.gz \
    dist/ChaosNoteViewer-plasmoid-0.2.0.plasmoid dist
```

`make-appdir.sh` puts the app, the Qt libraries and Qt's SQLite driver (the notes database needs it) into an AppDir.
`make-tarball.sh` turns it into the portable `tar.gz`. `build-packages.sh` makes the `.deb`, `.rpm` and Arch package from
the `tar.gz` and the widget. A package installs the tray app in `/opt/chaosnoteviewer` (started as `chaosnoteviewer`), the
menu entry, the icon and the widget for every user (`/usr/share/plasma/plasmoids`). A widget installed with
`kpackagetool6` in your home folder wins over the one from the package. The definition is `packaging/nfpm.yaml`.
