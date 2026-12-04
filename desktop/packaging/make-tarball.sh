#!/bin/sh
# make-tarball.sh VERSION ARCH APPDIR [OUTDIR]
#
# Turns the AppDir that linuxdeploy made (the tray app with the Qt libraries it needs) into the portable Linux build,
# OUTDIR/ChaosNoteViewer-VERSION-linux-ARCH.tar.gz (default OUTDIR: dist). ARCH is x86_64 or aarch64.
# Inside, one folder ChaosNoteViewer-VERSION-linux-ARCH/ with bin/chaosnoteviewer, the bundled lib/, plugins/, qml/,
# the .desktop file, the icon and LICENSE. Start it with bin/chaosnoteviewer. The same archive feeds build-packages.sh.
set -eu
VERSION=${1:?usage: make-tarball.sh VERSION ARCH APPDIR [OUTDIR]}
ARCH=${2:?arch x86_64|aarch64}
APPDIR=$(cd "${3:?appdir}" && pwd)
OUT=${4:-dist}
case "$ARCH" in x86_64|aarch64) ;; *) echo "ARCH must be x86_64 or aarch64, not $ARCH" >&2; exit 1 ;; esac
# OUTDIR is relative to where the script was started from, not to desktop/
mkdir -p "$OUT"
OUT=$(cd "$OUT" && pwd)
cd "$(dirname "$0")/.."

test -x "$APPDIR/usr/bin/chaosnoteviewer" || { echo "$APPDIR has no usr/bin/chaosnoteviewer" >&2; exit 1; }

name="ChaosNoteViewer-$VERSION-linux-$ARCH"
stage=$(mktemp -d)
trap 'rm -rf "$stage"' EXIT
mkdir "$stage/$name"
# usr/ of the AppDir is a normal prefix (bin/qt.conf points Qt at ../plugins and ../qml), share/ is only for the AppImage
for d in "$APPDIR"/usr/*; do
    [ "$(basename "$d")" = share ] || cp -a "$d" "$stage/$name/"
done
# a portable copy can't update itself: no install-kind (the AppImage step writes one into the AppDir)
rm -f "$stage/$name/bin/install-kind"
cp packaging/chaosnoteviewer.desktop packaging/chaosnoteviewer.png "$stage/$name/"
cp ../LICENSE "$stage/$name/"
chmod -R u+rw,go-w "$stage/$name"
chmod 0644 "$stage/$name/chaosnoteviewer.desktop" "$stage/$name/chaosnoteviewer.png" "$stage/$name/LICENSE"

file="$OUT/$name.tar.gz"
tar -czf "$file" --owner=0 --group=0 -C "$stage" "$name"
echo "$file"
