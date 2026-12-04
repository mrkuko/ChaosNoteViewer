<p align="center">
  <img src="docs/images/banner.jpg" alt="Chaos Note Viewer: notes with deadlines on your desktop and phone" width="100%">
</p>

<p align="center">
  Notes with deadlines on your desktop and your phone. Local-first, works offline,<br>
  and syncs end-to-end encrypted when you sign in.
</p>

<p align="center">
  <a href="../../releases?q=android-v&expanded=true"><img src="https://img.shields.io/github/v/release/mrkuko/ChaosNoteViewer?filter=android-v*&label=android&color=14a3a6" alt="Latest Android release"></a>
  <a href="../../releases?q=desktop-v&expanded=true"><img src="https://img.shields.io/github/v/release/mrkuko/ChaosNoteViewer?filter=desktop-v*&label=desktop&color=14a3a6" alt="Latest desktop release"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-GPL--3.0--or--later-14a3a6" alt="License: GPL-3.0-or-later"></a>
  <img src="https://img.shields.io/badge/platforms-Android%20%C2%B7%20KDE%20Plasma%20%C2%B7%20Linux%20%C2%B7%20Windows-0f6f73" alt="Platforms">
</p>

<p align="center">
  <img src="docs/images/android/list.png" alt="Open notes" width="240">
  &nbsp;
  <img src="docs/images/android/calendar-month.png" alt="Calendar of deadlines" width="240">
  &nbsp;
  <img src="docs/images/android/important.png" alt="Important notes, overdue below a divider" width="240">
</p>

## Features

**Notes**

- **Notes with deadlines.** A title, a description with clickable links, and an optional deadline. Overdue notes stand
  out in red.
- **Swipe to complete.** Pull a note to the left to mark it as done. The row stays in place for a few seconds with an
  **Undo**, so nothing disappears by accident. A tap only ever opens the note.
- **Stars.** Star the notes that matter. Stars sync between your devices, and the *Starred first* switch puts them on
  top of whatever order you chose.
- **Your order or sorted.** Drag notes into your own order, or sort them by name, deadline or creation date.
- **Tags.** Give a note a few short tags, picked from the ones your other notes already have. Tags sync with the note.
- **Markdown.** The description understands headings, lists and task lists, tables, quotes, code, bold, italic and
  strikethrough. Links stay clickable.
- **Pictures.** Paste a picture into a note with Ctrl+V on the desktop, or from the clipboard or the keyboard on
  Android. It is shrunk, kept with the note and synced encrypted like the text. The text only names it, for example
  `![img01.png](img01.png)`, so the description stays readable.

**Staying on top of deadlines**

- **Important.** Notes that are overdue or due within three days. Upcoming ones come first with the closest deadline on
  top. Overdue ones follow below a red *Overdue* divider. This view remembers its own sort.
- **Calendar.** A month or week view with a dot for every deadline. Pick a day to see what is due, complete it with
  a swipe, or press **+** to add a note due on that day.
- **Reminders** (Android). Every morning around 8:00, one notification for each note due today or overdue, with a
  **Done** button. No permanent "you have N notes" nagging.
- **Filters.** Open, completed, all and important notes, each with its count.
- **Filter by tags.** Choose one or several tags to narrow the list. The *Invert* switch turns it round and hides the
  notes that have them.
- **Ideas.** Every note tagged *Idea* gathers in its own view, finished or not.

**Your data**

- **Local-first.** Notes live in a database on the device. No account and no network needed.
- **Encrypted sync through your own Firebase project.** Sign in to sync between the desktop and the phone. The cloud
  is a free Firebase project that you create yourself, so your notes are never kept on somebody else's server. Notes
  are encrypted on the device with ChaCha20-Poly1305 before they leave it. The key exists only on your devices: the
  cloud stores ciphertext and never the key.
- **One scan to add a device.** A device that already syncs shows a QR code with the whole setup (your project and
  the encryption key). The new phone scans it and you only sign in.
- **Sync that keeps up.** Changes go out a couple of seconds after you make them, the open app pulls every 30 seconds,
  and on Android a background job syncs about every 15 minutes and as soon as the network is back.

**Everywhere**

- **Android app** with a home screen widget of your open notes.
- **KDE Plasma widget** and a **tray app** for Linux and Windows that pops up above the tray icon.
- **Packages for your system.** `.deb`, `.rpm` and Arch packages (x86_64 and ARM64) that install the tray app and the
  Plasma widget together, an AppImage, a Windows installer, and portable archives.
- **Updates.** Once a day the apps ask GitHub whether a newer version is out. The tray app installed from a Linux
  package, the AppImage and the Windows installer then update themselves: the new version is downloaded and checked in
  the background, one click installs it the same way the app was installed (your package manager asks for your
  password) and restarts the app. The Plasma widget, the portable builds and Android show the new version with a link
  to its release, so you choose when and how to update. Only that one request is sent, nothing about you or your notes.
  Settings turns it off or adds the nightly builds.

## Screenshots

### Android

<table>
  <tr>
    <td align="center"><img src="docs/images/android/swipe.png" alt="Swipe to complete" width="240"><br>Swipe left to complete</td>
    <td align="center"><img src="docs/images/android/undo.png" alt="Undo after a swipe" width="240"><br>Undo, right where the note was</td>
    <td align="center"><img src="docs/images/android/starred-first.png" alt="Starred first" width="240"><br>Starred notes first</td>
  </tr>
  <tr>
    <td align="center"><img src="docs/images/android/calendar-week.png" alt="Week view" width="240"><br>Calendar, week view</td>
    <td align="center"><img src="docs/images/android/calendar-swipe.png" alt="Completing from the calendar" width="240"><br>Complete from the calendar</td>
    <td align="center"><img src="docs/images/android/calendar-new-note.png" alt="New note due on the picked day" width="240"><br>New note on the picked day</td>
  </tr>
  <tr>
    <td align="center"><img src="docs/images/android/drawer.png" alt="Navigation" width="240"><br>Filters with counts, calendar</td>
    <td align="center"><img src="docs/images/android/important-sort.png" alt="Sorting in Important" width="240"><br>Sorting, per view</td>
    <td align="center"><img src="docs/images/android/deadline.png" alt="Picking a deadline" width="240"><br>Picking a deadline</td>
  </tr>
  <tr>
    <td align="center"><img src="docs/images/android/widget.png" alt="Home screen widget" width="240"><br>Home screen widget</td>
    <td align="center"><img src="docs/images/android/key.png" alt="Encryption key" width="240"><br>Your encryption key</td>
    <td align="center"><img src="docs/images/android/sync.png" alt="Sync" width="240"><br>Sync status</td>
  </tr>
  <tr>
    <td align="center"><img src="docs/images/android/tags-list.png" alt="Notes with tags" width="240"><br>Tags on every note</td>
    <td align="center"><img src="docs/images/android/tag-filter.png" alt="Filter by tag" width="240"><br>Filter by tags</td>
    <td align="center"><img src="docs/images/android/ideas.png" alt="Ideas view" width="240"><br>Ideas</td>
  </tr>
  <tr>
    <td align="center"><img src="docs/images/android/markdown-picture.png" alt="A note with a picture, a list and a table" width="240"><br>Markdown and pictures</td>
    <td align="center"><img src="docs/images/android/edit-tags.png" alt="Editing tags" width="240"><br>Editing a note with tags</td>
    <td></td>
  </tr>
</table>

### Desktop

The tray app and the Plasma widget share one interface.

<table>
  <tr>
    <td align="center"><img src="docs/images/desktop/important.png" alt="Important notes" width="360"><br>Important: upcoming, then overdue</td>
    <td align="center"><img src="docs/images/desktop/calendar-month.png" alt="Calendar, month view" width="360"><br>Calendar of deadlines</td>
  </tr>
  <tr>
    <td align="center"><img src="docs/images/desktop/edit.png" alt="Editing a note" width="360"><br>Editing with a deadline</td>
    <td align="center"><img src="docs/images/desktop/calendar-week.png" alt="Calendar, week view" width="360"><br>Week view</td>
  </tr>
  <tr>
    <td align="center"><img src="docs/images/desktop/confirm-delete.png" alt="Confirm before deleting" width="360"><br>Nothing is deleted without asking</td>
    <td align="center"><img src="docs/images/desktop/settings.png" alt="Settings" width="360"><br>Settings, works without an account</td>
  </tr>
</table>

## Get it

The files are in the [desktop releases](../../releases?q=desktop-v&expanded=true) (tags `desktop-v*`) and the
[Android releases](../../releases?q=android-v&expanded=true) (tags `android-v*`). Each release lists its exact file
names. ARM64 files are next to the x86_64 ones.

| System | File | Install |
|---|---|---|
| Debian, Ubuntu, Linux Mint | `chaosnoteviewer_VERSION_amd64.deb` | `sudo apt install ./chaosnoteviewer_*.deb` |
| Fedora | `chaosnoteviewer-VERSION-1.x86_64.rpm` | `sudo dnf install ./chaosnoteviewer-*.rpm` |
| Arch Linux, EndeavourOS, Manjaro | `chaosnoteviewer-VERSION-1-x86_64.pkg.tar.zst` | `sudo pacman -U chaosnoteviewer-*.pkg.tar.zst` |
| Any Linux, AppImage | `ChaosNoteViewer-VERSION-linux-x86_64.AppImage` | `chmod +x` the file, then run it |
| Any Linux, portable | `ChaosNoteViewer-VERSION-linux-x86_64.tar.gz` | unpack anywhere, run `bin/chaosnoteviewer` |
| Windows 10/11 | `ChaosNoteViewer-VERSION-windows-x64.msi` | double-click it (no administrator rights needed) |
| Windows, portable | `ChaosNoteViewer-VERSION-windows-x64.zip` | unzip anywhere, run `chaosnoteviewer.exe` |
| KDE Plasma 6 widget only | `ChaosNoteViewer-plasmoid-VERSION.plasmoid` | `kpackagetool6 -t Plasma/Applet -i ChaosNoteViewer-plasmoid-*.plasmoid` |
| Android 9 or newer | `ChaosNoteViewer-VERSION.apk` | open it on the phone and allow the install |

The Linux packages also install the Plasma widget for every user, so you get the tray app and the widget in one go.
If you installed the widget before from a `.plasmoid` file, remove that copy first
(`kpackagetool6 -t Plasma/Applet -r org.kde.plasma.chaosnoteviewer`), it would hide the one from the package. The
Linux builds need glibc 2.35 or newer on x86_64 (Ubuntu 22.04, Debian 12, Fedora 36 and later) and 2.39 or newer on
ARM64. Nothing is signed, so Windows may show "Windows protected your PC": More info, Run anyway. Checksums of every
release are in its `SHA256SUMS`.

The source and the build instructions are on the [`desktop`](../../tree/desktop/desktop) and
[`android`](../../tree/android/android) branches.

## Sync with your own Firebase project

The apps work fully without it. To sync, every user brings their own Firebase project: nothing of a project is built
into the apps, and no notes ever pass through a server of the author. Firebase's free Spark plan is enough.

**Set up the project once:**

1. Create a project in the [Firebase console](https://console.firebase.google.com/).
2. **Authentication** → Get started → Sign-in method: enable **Email/Password**.
3. **Firestore Database** → Create database. Then, on its **Rules** tab, replace the rules with the contents of
   [core/firebase/firestore.rules](core/firebase/firestore.rules) and press Publish. They let each account read and
   write only its own notes, and only with a verified email.
4. **Project settings** → General: note the **Project ID** and the **Web API key**. (If the key field is empty, add a
   Web app on the same page. Its `firebaseConfig` snippet shows the key as `apiKey`.)

**First device:** the apps ask for these two values on first start, or later in Settings (Firebase project). Pasting
the whole `firebaseConfig` snippet into the key field works too. Then create an account, open the link in the
verification email, and the app creates your encryption key: store it somewhere safe.

**Next devices:** on the device that already syncs, open Settings → Show key. It shows a QR code with the project and
the encryption key (the [setup code](core/crypto/README.md#setup-code)). Scan it on the new phone's first start, or
use Copy setup code and paste it on another computer, then sign in with the same email and password. The sign-in is
never part of the code: whoever sees it still needs your password.

The Web API key is not a secret in Firebase's sense. It identifies the project and grants nothing. What protects your
notes are the security rules, your password and the encryption key.

## How the encryption works

The first device you sign in on creates a random 256-bit key and shows it to you as text and as a QR code. Other
devices ask you to type it in or scan it. Each note is encrypted separately (ChaCha20-Poly1305, its id bound in as associated data), so the server can't
read, swap or mix notes. To tell a wrong key from a right one, the cloud keeps one known text encrypted with your key,
never the key itself. Lose every device and the key, and the notes in the cloud can't be read by anyone, including you.

The format is specified in [core/crypto/](core/crypto/), with test vectors every client is checked against.

## How this repository works

The clients share one contract and nothing else: the database schema, the encryption format, the setup code and the
Firestore rules. So the repository is split the same way. `main` holds the shared contract and this page. Each client
lives on its own long-lived branch with its own release cycle, and gets every change of `main` merged in
automatically.

[![Cascade](https://github.com/mrkuko/ChaosNoteViewer/actions/workflows/cascade.yml/badge.svg)](../../actions/workflows/cascade.yml)
[![Release Android](https://github.com/mrkuko/ChaosNoteViewer/actions/workflows/release-android.yml/badge.svg)](../../actions/workflows/release-android.yml)
[![Release Desktop](https://github.com/mrkuko/ChaosNoteViewer/actions/workflows/release-desktop.yml/badge.svg)](../../actions/workflows/release-desktop.yml)

```mermaid
flowchart LR
    main["main<br/>core/: schema, crypto,<br/>Firestore rules, assets"]
    android["android<br/>Kotlin, Jetpack Compose"]
    desktop["desktop<br/>Qt 6 tray app,<br/>Plasma 6 widget"]
    ra["android-vX.Y.Z<br/>APK, AAB"]
    rd["desktop-vX.Y.Z<br/>Windows installer and zip,<br/>.deb, .rpm, Arch packages,<br/>AppImages, .plasmoid"]
    main -- "cascade<br/>(on every push)" --> android
    main -- "cascade<br/>(on every push)" --> desktop
    android -- "tag" --> ra
    desktop -- "tag" --> rd
```

| Branch | What is on it | Code |
|---|---|---|
| `main` | the shared contract, the docs, this README | [core/](core/) |
| `android` | the Android app, plus everything from `main` | [android/](../../tree/android/android) |
| `desktop` | the tray app for Linux and Windows and the Plasma widget, plus everything from `main` | [desktop/](../../tree/desktop/desktop) |

**The rules:**

- **Changes flow one way:** `main` into the client branches, never back. A change to the shared contract is made on
  `main` first, then each client adopts it on its branch.
- **Cascade** ([`.github/workflows/cascade.yml`](.github/workflows/cascade.yml)): every push to `main` merges it into
  `android` and `desktop`. A conflict inside the client's own folder is resolved in the client's favour (its README,
  for example). A conflict anywhere else stops the merge and opens a pull request and an issue for a human.
- **Releases are tags on the client's branch:** `android-vX.Y.Z` or `desktop-vX.Y.Z`. The release workflow lives on that
  branch and refuses a tag from anywhere else. `X.Y.0` becomes a draft that is published by hand, `X.Y.Z` with Z > 0 a
  pre-release. The notes are written from the commit messages, grouped by type
  ([conventional commits](https://www.conventionalcommits.org/): `feat(scope): ...`, `fix: ...`).
- **Every client is checked against the contract:** the encryption test vectors in [core/crypto/](core/crypto/), the
  migrations in [core/storage/migrations/](core/storage/migrations/), the Firestore rules tests in
  [core/firebase/](core/firebase/), the update check cases in [core/updates/](core/updates/).

What `main` itself holds:

- [core/firebase/](core/firebase/): Firestore security rules, their tests and the emulator setup
- [core/storage/migrations/](core/storage/migrations/): the local database schema
- [core/crypto/](core/crypto/): the encryption format, test vectors and the setup code
- [core/updates/](core/updates/): how the apps find a newer release, with the test cases every client runs
- [core/assets/](core/assets/): the logo and icons

## Contributing

Bug reports and ideas are welcome in [issues](../../issues). For a pull request, open an issue first so we can agree
on the change, then aim it at the right branch: `main` for the shared contract (`core/`) and the docs, `android` or
`desktop` for a client. Contributions are accepted under the project's license.

## License

[GPL-3.0-or-later](LICENSE). Copyright (c) 2026 Emanuel Cisar.

Other licensing terms, for example for use in a closed-source product, are available from the author: open an
[issue](../../issues).
