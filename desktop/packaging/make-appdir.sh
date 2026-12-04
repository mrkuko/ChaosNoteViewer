#!/bin/sh
# make-appdir.sh BUILD_DIR [APPDIR]
#
# Puts the built tray app (BUILD_DIR/chaosnoteviewer) and the Qt libraries it needs into an AppDir (default AppDir),
# the common input of the AppImage, the portable tar.gz (make-tarball.sh) and the Linux packages (build-packages.sh).
# Needs linuxdeploy and linuxdeploy-plugin-qt on PATH and QMAKE set to the qmake of the Qt it was built with
# (LD_LIBRARY_PATH must reach that Qt's lib/ too). Make the AppImage afterwards with:
#   linuxdeploy --appdir APPDIR --output appimage
set -eu
BUILD=$(cd "${1:?usage: make-appdir.sh BUILD_DIR [APPDIR]}" && pwd)
APPDIR=${2:-AppDir}
: "${QMAKE:?set QMAKE to the qmake of the Qt the app was built with}"
here=$(cd "$(dirname "$0")/.." && pwd)

export QML_SOURCES_PATHS="$here/qml:$here/shared"
linuxdeploy --appdir "$APPDIR" -e "$BUILD/chaosnoteviewer" \
    -d "$here/packaging/chaosnoteviewer.desktop" -i "$here/packaging/chaosnoteviewer.png" --plugin qt

# The notes are kept with QtQuick.LocalStorage, which needs Qt's SQLite driver. linuxdeploy-plugin-qt only deploys the
# sql drivers all together (PostgreSQL, MySQL, ODBC... whose client libraries are not there), so this one is added by
# hand. It needs nothing but Qt6Sql and Qt6Core, and finds them through its RUNPATH ($ORIGIN/../../lib).
plugins=$("$QMAKE" -query QT_INSTALL_PLUGINS)
mkdir -p "$APPDIR/usr/plugins/sqldrivers"
cp "$plugins/sqldrivers/libqsqlite.so" "$APPDIR/usr/plugins/sqldrivers/"
