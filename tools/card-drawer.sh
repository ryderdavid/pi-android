#!/bin/bash
# The app as the Mac's own renderer of the assistant's cards (openspec draw-cards-without-the-phone D5): the debug build in
# an emulator that shows one screen, which draws what the daemon asks for. Nothing here touches a phone.
#
#   tools/card-drawer.sh up       make the emulator if there is none, start it, install the build, open the drawer
#   tools/card-drawer.sh run      the same, then stay: bring it back when it is gone, follow the daemon to its next port
#   tools/card-drawer.sh status   what is there now
#   tools/card-drawer.sh down     stop the emulator that this script started
#
# PI_DRAWER_APK       the debug build to install (default: app/build/outputs/apk/debug/app-debug.apk beside this script,
#                     or the one that `up` installed last)
# PI_DRAWER_CONFIG    the daemon's config with `port` and `bearerToken` (default: ~/.config/pi-remote-daemon/config.json)
# PI_DRAWER_PORT      the emulator's console port (default 5596; adb sees it as emulator-5596)
set -u
here="$(cd "$(dirname "$0")/.." && pwd)"
AVD=PiCardDrawer
PORT="${PI_DRAWER_PORT:-5596}"; SERIAL="emulator-$PORT"
CONFIG="${PI_DRAWER_CONFIG:-$HOME/.config/pi-remote-daemon/config.json}"
STATE="$HOME/.local/state/pi-card-drawer"; mkdir -p "$STATE"
APK="${PI_DRAWER_APK:-$here/app/build/outputs/apk/debug/app-debug.apk}"
SDK="${ANDROID_HOME:-}"
[ -d "$SDK" ] || SDK="$(sed -n 's/^sdk.dir=//p' "$here/local.properties" 2>/dev/null)"
[ -d "$SDK" ] || SDK="$HOME/Library/Android/sdk"
adb="$SDK/platform-tools/adb"; emulator="$SDK/emulator/emulator"
say() { echo "$(date '+%H:%M:%S') $*"; }
on() { "$adb" -s "$SERIAL" "$@"; }
booted() { [ "$(on shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ]; }
field() { python3 -c 'import json,sys; print(json.load(open(sys.argv[1])).get(sys.argv[2],""))' "$CONFIG" "$1" 2>/dev/null; }

make() {
  "$emulator" -list-avds 2>/dev/null | grep -qx "$AVD" && return 0
  local image; image="$(ls -d "$SDK"/system-images/android-3[5-9]*/*/arm64-v8a 2>/dev/null | grep -v '/default/' | sort | head -1)"
  [ -n "$image" ] || image="$(ls -d "$SDK"/system-images/*/*/arm64-v8a 2>/dev/null | sort | tail -1)"
  [ -n "$image" ] || { say "No Android system image is installed, so no emulator can be made."; return 1; }
  local package="system-images;$(echo "${image#"$SDK"/system-images/}" | tr / ';')"
  local tool; tool="$(ls "$SDK"/cmdline-tools/*/bin/avdmanager 2>/dev/null | tail -1)"
  [ -x "$tool" ] || { say "avdmanager is missing in $SDK/cmdline-tools."; return 1; }
  say "Making the emulator $AVD from $package"
  echo no | "$tool" create avd -n "$AVD" -k "$package" -d pixel_6 >/dev/null || return 1
  # Small: it shows one screen and is never looked at.
  local ini="${ANDROID_AVD_HOME:-$HOME/.android/avd}/$AVD.avd/config.ini"
  { echo "hw.ramSize=2048"; echo "disk.dataPartition.size=2G"; echo "hw.keyboard=yes"; echo "hw.audioInput=no"; echo "hw.audioOutput=no"; } >> "$ini"
}

start() {
  booted && return 0
  make || return 1
  say "Starting $AVD on $SERIAL"
  nohup "$emulator" -avd "$AVD" -port "$PORT" -no-window -no-audio -no-boot-anim -no-snapshot-save -netdelay none -netspeed full > "$STATE/emulator.log" 2>&1 &
  echo $! > "$STATE/emulator.pid"
  for _ in $(seq 1 120); do booted && break; sleep 2; done
  booted || { say "The emulator did not start in four minutes. See $STATE/emulator.log"; return 1; }
  # Frames stop when the screen sleeps, and then nothing is drawn.
  on shell svc power stayon true >/dev/null 2>&1; on shell settings put system screen_off_timeout 2147483647 >/dev/null 2>&1
  on shell settings put global window_animation_scale 0 >/dev/null 2>&1; on shell settings put global transition_animation_scale 0 >/dev/null 2>&1
  on shell input keyevent KEYCODE_WAKEUP >/dev/null 2>&1; on shell wm dismiss-keyguard >/dev/null 2>&1
}

install() {
  [ -f "$APK" ] || APK="$STATE/app-debug.apk"
  [ -f "$APK" ] || { say "No debug build to install. Build one with ./gradlew :app:assembleDebug, or name it in PI_DRAWER_APK."; return 1; }
  local sum; sum="$(shasum -a 256 "$APK" | cut -c1-16)"
  if [ "$(on shell cat /data/local/tmp/pi-card-drawer.sum 2>/dev/null | tr -d '\r')" != "$sum" ] || ! on shell pm path pi.mac >/dev/null 2>&1; then
    say "Installing $(basename "$APK") ($sum)"
    on install -r -g "$APK" >/dev/null || return 1
    on shell "echo $sum > /data/local/tmp/pi-card-drawer.sum"
    # `run` under launchd has no build folder, so it keeps the one it was given last.
    [ "$APK" = "$STATE/app-debug.apk" ] || cp "$APK" "$STATE/app-debug.apk"
    opened=""
  fi
}

opened=""
open() {
  local port token; port="$(field port)"; token="$(field bearerToken)"
  [ -n "$port" ] && [ -n "$token" ] || { say "No port or token in $CONFIG."; return 1; }
  local front; front="$(on shell dumpsys activity activities 2>/dev/null | grep -m1 -E 'topResumedActivity|mResumedActivity')"
  [ "$opened" = "$port" ] && echo "$front" | grep -q CardDrawerActivity && return 0
  say "Opening the drawer for the daemon on port $port"
  on shell input keyevent KEYCODE_WAKEUP >/dev/null 2>&1
  on shell am start -n pi.mac/app.pi.drawer.CardDrawerActivity --es endpoint "http://10.0.2.2:$port" --es token "$token" >/dev/null || return 1
  opened="$port"
}

up() { start && install && open; }

case "${1:-}" in
  up) up && say "The drawer is up." ;;
  run)
    # launchd starts this once; it ends only when it is told to.
    trap 'exit 0' TERM INT
    while true; do up || say "Not up; trying again in a minute."; sleep 60 & wait $!; done ;;
  status)
    if booted; then
      say "$AVD runs as $SERIAL."
      on shell dumpsys activity activities 2>/dev/null | grep -m1 -E 'topResumedActivity|mResumedActivity' | grep -q CardDrawerActivity && say "The drawer is in front." || say "The drawer is not in front."
    else say "$AVD is not running."; fi ;;
  down)
    booted && on emu kill >/dev/null 2>&1
    rm -f "$STATE/emulator.pid"; say "Stopped." ;;
  *) sed -n '2,15p' "$0"; exit 2 ;;
esac
