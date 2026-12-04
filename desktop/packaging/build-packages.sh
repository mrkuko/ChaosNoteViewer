#!/bin/sh
# build-packages.sh VERSION ARCH TARBALL PLASMOID [OUTDIR]
#
# Builds the .deb, .rpm and Arch package (OUTDIR, default dist) from the portable Linux build (make-tarball.sh) and the
# Plasma widget (make-plasmoid.sh). One package installs both:
#   /opt/chaosnoteviewer                                    the tray app with its Qt libraries
#   /usr/bin/chaosnoteviewer                                symlink to it
#   /usr/share/applications, /usr/share/icons/hicolor       menu entry and icon (the widget uses the same icon)
#   /usr/share/plasma/plasmoids/org.kde.plasma.chaosnoteviewer   the widget, for every user
# ARCH is x86_64 or aarch64. Needs `nfpm` (v2.41) or Docker. The definition is packaging/nfpm.yaml, completed with the
# list of files in build/pkgroot/nfpm.yaml.
set -eu
VERSION=${1:?usage: build-packages.sh VERSION ARCH TARBALL PLASMOID [OUTDIR]}
ARCH=${2:?arch x86_64|aarch64}
TARBALL=$(cd "$(dirname "${3:?tarball}")" && pwd)/$(basename "$3")
PLASMOID=$(cd "$(dirname "${4:?plasmoid}")" && pwd)/$(basename "$4")
OUT=${5:-dist}
case "$ARCH" in
    x86_64) NFPM_ARCH=amd64 GLIBC_MIN=2.35 ;;
    aarch64) NFPM_ARCH=arm64 GLIBC_MIN=2.39 ;;
    *) echo "ARCH must be x86_64 or aarch64, not $ARCH" >&2; exit 1 ;;
esac
mkdir -p "$OUT"
OUT=$(cd "$OUT" && pwd)
cd "$(dirname "$0")/.."

# nfpm does not expand variables in contents[].src: everything is staged under fixed paths first
root=build/pkgroot
rm -rf "$root"
mkdir -p "$root/opt/chaosnoteviewer" "$root/plasmoid"
tar -xzf "$TARBALL" -C "$root/opt/chaosnoteviewer" --strip-components=1
test -x "$root/opt/chaosnoteviewer/bin/chaosnoteviewer" || { echo "$TARBALL has no bin/chaosnoteviewer" >&2; exit 1; }
mv "$root/opt/chaosnoteviewer/chaosnoteviewer.desktop" "$root/opt/chaosnoteviewer/chaosnoteviewer.png" \
   "$root/opt/chaosnoteviewer/LICENSE" "$root/"
(cd "$root/plasmoid" && unzip -q "$PLASMOID")
grep -q "\"Version\": \"$VERSION\"" "$root/plasmoid/metadata.json" || { echo "$PLASMOID is not version $VERSION" >&2; exit 1; }
# files from a checkout on a FAT/NTFS drive or with an odd umask: nothing in a package may be writable by others
find "$root/plasmoid" -type d -exec chmod 0755 {} + && find "$root/plasmoid" -type f -exec chmod 0644 {} +
chmod -R go-w "$root/opt"
# how this copy was installed, read by the app's updater (src/Updater.cpp): written per format in the loop below
printf 'deb\n' > "$root/opt/chaosnoteviewer/bin/install-kind"
chmod 0644 "$root/opt/chaosnoteviewer/bin/install-kind"

# every directory (0755) and file (its own mode, so libraries and programs stay executable and data files not) as its
# own entry after `contents:`, the last key of nfpm.yaml
entries() {  # entries STAGED_DIR TARGET_DIR
    printf '  - dst: "%s"\n    type: dir\n    file_info: {mode: 0755}\n' "$2"
    (cd "$1" && find . -mindepth 1 | LC_ALL=C sort) | while read -r p; do
        p=${p#./}
        if [ -L "$1/$p" ]; then
            printf '  - src: "%s"\n    dst: "%s/%s"\n    type: symlink\n' "$(readlink "$1/$p")" "$2" "$p"
        elif [ -d "$1/$p" ]; then
            printf '  - dst: "%s/%s"\n    type: dir\n    file_info: {mode: 0755}\n' "$2" "$p"
        else
            printf '  - src: "%s/%s"\n    dst: "%s/%s"\n    file_info: {mode: 0%s}\n' "$1" "$p" "$2" "$p" "$(stat -c %a "$1/$p")"
        fi
    done
}
{
    cat packaging/nfpm.yaml
    entries "$root/opt/chaosnoteviewer" /opt/chaosnoteviewer
    entries "$root/plasmoid" /usr/share/plasma/plasmoids/org.kde.plasma.chaosnoteviewer
} > "$root/nfpm.yaml"

export VERSION NFPM_ARCH GLIBC_MIN
for fmt in deb rpm archlinux; do
    case $fmt in archlinux) kind=arch ;; *) kind=$fmt ;; esac
    printf '%s\n' "$kind" > "$root/opt/chaosnoteviewer/bin/install-kind"
    if command -v nfpm >/dev/null 2>&1; then
        nfpm package -p "$fmt" -f "$root/nfpm.yaml" -t "$OUT/"
    else
        docker run --rm -e VERSION -e NFPM_ARCH -e GLIBC_MIN -v "$PWD":/work -v "$OUT":/out -w /work goreleaser/nfpm:v2.41.0 \
            package -p "$fmt" -f "$root/nfpm.yaml" -t /out/
    fi
done
rm -rf "$root"
