#!/bin/sh
# Builds a separate Magisk module that installs Mereview as a privileged system app.
# Usage: tools/magisk/build-module.sh [path/to/mereview.apk]
set -e
ROOT=$(cd "$(dirname "$0")/../.." && pwd)
APK=${1:-$ROOT/app/build/outputs/apk/debug/app-debug.apk}
[ -f "$APK" ] || { echo "No APK at $APK: build it first (./build.sh)" >&2; exit 1; }
VERSION=${MEREVIEW_VERSION:-$(sed -n 's/.*versionName = .*"\(.*\)".*/\1/p' "$ROOT/app/build.gradle.kts" | head -1)}

WORK=$(mktemp -d)
trap 'rm -rf "$WORK"' EXIT
mkdir -p "$WORK/system/priv-app/Mereview" "$WORK/system/etc/permissions" "$WORK/META-INF/com/google/android"
cp "$APK" "$WORK/system/priv-app/Mereview/Mereview.apk"
cp "$ROOT/tools/magisk/privapp-permissions-mereview.xml" "$WORK/system/etc/permissions/"
cat > "$WORK/module.prop" <<PROP
id=mereview
name=Mereview (privileged)
version=$VERSION
versionCode=1
author=Mereview contributors
description=Installs Mereview as a privileged app for supported car-audio routing.
PROP
cat > "$WORK/META-INF/com/google/android/update-binary" <<'BIN'
#!/sbin/sh
umask 022
ui_print() { echo "$1"; }
OUTFD=$2
ZIPFILE=$3
. /data/adb/magisk/util_functions.sh
install_module
exit 0
BIN
echo "#MAGISK" > "$WORK/META-INF/com/google/android/updater-script"

mkdir -p "$ROOT/build"
OUT="$ROOT/build/mereview-magisk.zip"
rm -f "$OUT"
(cd "$WORK" && zip -qr "$OUT" .)
echo "$OUT"
