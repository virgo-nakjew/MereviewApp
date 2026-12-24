#!/bin/sh
# Desktop head unit for Mereview (or the official Android Auto app) connected through adb.
#
#   ./headunit.sh                 Mereview on the phone/emulator, through Mereview Desktop Head Unit
#   ./headunit.sh google          Official Android Auto, through Google's Desktop Head Unit
#
# The Mereview head unit can also simulate a Paris -> Marseille drive and send GPS updates to an
# Android Emulator. Extra options are passed through, e.g.:
#   ./headunit.sh --res 1920x1080 --time-scale 10 --speed 110 --rhd
#   ./headunit.sh google --time-scale 60
set -e
case "$1" in
    -h|--help)
        awk 'NR > 1 && !/^#/ { exit } NR > 1 { sub(/^# ?/, ""); print }' "$0"
        exit 0 ;;
esac
cd "$(dirname "$0")"
ROOT=$(pwd)

MODE=mereview
case "$1" in
    google|official|aa) MODE=google; shift ;;
    mereview) shift ;;
esac

command -v adb >/dev/null || { echo "adb not found (Android SDK platform-tools)" >&2; exit 1; }
SERIAL=${ANDROID_SERIAL:-$(adb devices | awk 'NR>1 && $2=="device" {print $1; exit}')}
[ -n "$SERIAL" ] || { echo "No phone or emulator found by adb. Plug one in (USB debugging on) or start an emulator." >&2; exit 1; }
export ANDROID_SERIAL=$SERIAL
echo "Phone/emulator: $SERIAL"

# Mereview's current transport socket remains @aare_hu for protocol compatibility.
if [ "$MODE" = mereview ]; then
    adb forward tcp:5277 localabstract:aare_hu >/dev/null
    command -v ffmpeg >/dev/null || { echo "ffmpeg not found: install it (it decodes the car screen)" >&2; exit 1; }
    if ! adb shell pm path com.virgonakjew.mereview >/dev/null 2>&1; then
        echo "Mereview isn't installed on $SERIAL: ./build.sh && adb install -r app/build/outputs/apk/debug/app-debug.apk" >&2
        exit 1
    fi
    adb shell am start -n com.virgonakjew.mereview/.ui.MainActivity --ez hu_server true >/dev/null 2>&1 || true
    listening() { adb shell cat /proc/net/unix 2>/dev/null | grep -q '@aare_hu'; }
    i=0
    while ! listening && [ $i -lt 10 ]; do sleep 1; i=$((i + 1)); done
    if ! listening; then
        echo "Mereview's head unit server isn't listening yet. Open Mereview and turn on" >&2
        echo "\"Head unit server\" (release builds may require enabling it in the app)." >&2
    fi

    BIN="$ROOT/headunit/build/install/mereview-headunit/bin/mereview-headunit"
    STAMP="$ROOT/headunit/build/sources.cksum"
    SUM=$(find "$ROOT/headunit/src" "$ROOT/aap/src" "$ROOT/headunit/build.gradle.kts" "$ROOT/aap/build.gradle.kts" -type f | sort | xargs cat | cksum)
    if [ ! -x "$BIN" ] || [ "$(cat "$STAMP" 2>/dev/null)" != "$SUM" ]; then
        echo "Building Mereview Desktop Head Unit…"
        "$ROOT/build.sh" :headunit:installDist --console=plain -q
        echo "$SUM" > "$STAMP"
    fi
    exec "$BIN" --serial "$SERIAL" "$@"
fi

# ---- Official Android Auto, with Google's Desktop Head Unit (DHU)
adb forward tcp:5277 tcp:5277 >/dev/null
DHU=""
for d in "${ANDROID_HOME:-$HOME/Android/Sdk}/extras/google/auto" "$HOME/.cache/mereview/dhu"; do
    [ -x "$d/desktop-head-unit" ] && DHU="$d" && break
done
if [ -z "$DHU" ]; then
    echo "Downloading Google's Desktop Head Unit (Android SDK package extras;google;auto)…"
    DHU="$HOME/.cache/mereview/dhu"
    mkdir -p "$DHU"
    curl -fsSL -o "$DHU/dhu.zip" https://dl.google.com/android/repository/desktop-head-unit-linux-x64_r02.1.zip
    unzip -q -o "$DHU/dhu.zip" -d "$DHU" && rm "$DHU/dhu.zip"
fi
if ldd "$DHU/desktop-head-unit" 2>/dev/null | grep -q 'not found'; then
    NDKLIB=$(ls -d "${ANDROID_HOME:-$HOME/Android/Sdk}"/ndk/*/toolchains/llvm/prebuilt/linux-x86_64/lib/x86_64-unknown-linux-gnu 2>/dev/null | tail -1)
    export LD_LIBRARY_PATH="$DHU:$NDKLIB${LD_LIBRARY_PATH:+:$LD_LIBRARY_PATH}"
fi

cat <<'EOF'
On the phone, in Android Auto: Settings > tap "Version" 10 times > menu (⋮) > Developer settings,
then menu > "Start head unit server". The DHU connects as soon as it runs.
DHU console: "day"/"night", "restrict"/"unrestrict" (driving), "mic begin", "keycode back"...
EOF

GPS_PID=""
case "$SERIAL" in emulator-*)
    BIN="$ROOT/headunit/build/install/mereview-headunit/bin/mereview-headunit"
    [ -x "$BIN" ] || "$ROOT/build.sh" :headunit:installDist --console=plain -q
    AARE_HEADUNIT_GPS_ONLY=1 "$BIN" --gps-only --serial "$SERIAL" "$@" &
    GPS_PID=$!
    trap '[ -n "$GPS_PID" ] && kill "$GPS_PID" 2>/dev/null' EXIT INT TERM
    echo "Driving the emulator GPS from Paris to Marseille (pid $GPS_PID)."
    ;;
esac

CONFIG="$DHU/config/default_720p.ini"
for a in "$@"; do case "$a" in 1920x1080) CONFIG="$DHU/config/default_1080p.ini" ;; 800x480) CONFIG="$DHU/config/default.ini" ;; esac; done
"$DHU/desktop-head-unit" -c "$CONFIG" -a
