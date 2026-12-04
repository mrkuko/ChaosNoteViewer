#!/bin/sh
# check-version.sh [VERSION]
#
# The desktop version lives in CMakeLists.txt (project(... VERSION x.y.z)) and, for the Plasma widget installed by
# install.sh, in plasmoid/metadata.json ("Version"). Both must say the same. Prints that version.
# With VERSION (the release tag without "desktop-v") it also fails unless both files say exactly VERSION.
# A release bumps both in its own commit: chore: release desktop vX.Y.Z
set -eu
cd "$(dirname "$0")/.."

cmake=$(sed -n 's/^project([^ ]* VERSION \([0-9][0-9.]*\).*/\1/p' CMakeLists.txt)
widget=$(sed -n 's/.*"Version": *"\([^"]*\)".*/\1/p' plasmoid/metadata.json)

[ -n "$cmake" ] || { echo "no version found in CMakeLists.txt" >&2; exit 1; }
if [ "$cmake" != "$widget" ]; then
    echo "CMakeLists.txt says $cmake but plasmoid/metadata.json says $widget" >&2
    exit 1
fi
if [ $# -gt 0 ] && [ "$1" != "$cmake" ]; then
    echo "the tag is $1 but CMakeLists.txt and plasmoid/metadata.json say $cmake: commit the version bump first" >&2
    exit 1
fi
echo "$cmake"
