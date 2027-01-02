#!/bin/bash
# Produce a privately signed build (target 36; PI_TARGET_SDK=28 by hand for the old one).
# The stable key stays outside the checkout.
set -euo pipefail
umask 077
cd "$(dirname "$0")/.."
signing="$HOME/.config/pi-studio-signing"
if [[ "${1:-}" == "--init" ]]; then
  mkdir -m 700 "$signing"
  openssl req -newkey rsa:3072 -nodes -x509 -sha256 -days 11000 \
    -subj '/CN=Pi Studio Android/' -keyout "$signing/key.pem" -out "$signing/cert.pem"
fi
test -f "$signing/key.pem"
test -f "$signing/cert.pem"
python3 - "$signing" <<'PY'
import os, pathlib, sys
root = pathlib.Path(sys.argv[1])
for path in (root, root / 'key.pem', root / 'cert.pem'):
    info = path.lstat()
    if path.is_symlink() or info.st_uid != os.getuid() or info.st_mode & 0o077:
        raise SystemExit("Check owner or private permissions on the signing directory and files")
PY
target="${PI_TARGET_SDK:-36}"
[[ "$target" == 28 || "$target" == 36 ]] || { echo "PI_TARGET_SDK must be 28 or 36" >&2; exit 1; }
if [[ "${1:-}" != "--verify" ]]; then
# Nobody waits for CI (openspec faster-releases), so an earlier failure is told here. The build goes on.
bash tools/ci-status.sh || true
# Its place in line (openspec show-builds-in-line). This stops here unless it is exactly the latest main (openspec build-from-main).
build="$(node tools/build-line.mjs start $$)"
trap 'node tools/build-line.mjs finish "$build" failed' EXIT
export PI_KEY_ALIAS=pi
PI_KEYSTORE="$(mktemp "$signing/build.XXXXXXXX")"
export PI_KEYSTORE
trap 'unlink "$PI_KEYSTORE"; node tools/build-line.mjs finish "$build" failed' EXIT
PI_KEYSTORE_PASSWORD="$(openssl rand -hex 32)"
export PI_KEYSTORE_PASSWORD
export PI_KEY_PASSWORD="$PI_KEYSTORE_PASSWORD"
openssl pkcs12 -export -in "$signing/cert.pem" -inkey "$signing/key.pem" \
  -name "$PI_KEY_ALIAS" -out "$PI_KEYSTORE" -passout env:PI_KEYSTORE_PASSWORD
./gradlew :app:assembleRelease -Ppi.targetSdk="$target" ${PI_VERSION_CODE:+-Ppi.versionCode="$PI_VERSION_CODE"} --no-daemon \
  -Dorg.gradle.jvmargs="-Xmx6g -XX:MaxMetaspaceSize=1024m -XX:+UseG1GC -Dfile.encoding=UTF-8" \
  -Dorg.gradle.workers.max=4 -Pkotlin.compiler.execution.strategy=in-process \
  -Pkotlin.incremental=true --console=plain
fi
apk=app/build/outputs/apk/release/app-release.apk
tools="$ANDROID_HOME/build-tools/37.0.0"
digest="$(openssl x509 -in "$signing/cert.pem" -outform DER | shasum -a 256 | cut -d' ' -f1)"
signatures="$("$tools/apksigner" verify --print-certs "$apk")"
actual="$(awk '/certificate SHA-256 digest:/ {print $NF}' <<< "$signatures" | sort -u)"
[[ "$actual" == "$digest" ]] || { echo "Unrecognized signing identity" >&2; exit 1; }
echo "Verified Studio certificate SHA-256 $digest"
"$tools/aapt" dump badging "$apk" | grep -E "^package: name='pi.mac'|^targetSdkVersion:'$target'" | awk 'END { if (NR != 2) exit 1 }'
unzip -Z1 "$apk" | grep -E '^(assets/runtime/(pi-engine|ubuntu-base|node).tgz|lib/arm64-v8a/libstudio-pty.so)$' | awk 'END { if (NR != 4) exit 1 }'
# Git ignores these, so a fresh checkout lacks them, and the phone's own engine then does not start (pia-f0n).
missing="$(comm -23 <(cd app/src/main/assets && ls runtime-revision.txt runtime-payloads/* 2>/dev/null | sed 's#^#assets/#' | sort) <(unzip -Z1 "$apk" | sort))"
count="$(unzip -Z1 "$apk" | grep -cE '^assets/(runtime-revision.txt|runtime-payloads/.+\.(digest|list))$' || true)"
[[ -z "$missing" && "$count" -ge 23 ]] || { echo "The APK lacks files of the phone's own engine ($count of at least 23). Run node tools/fetch-runtime.mjs first. $missing" >&2; exit 1; }
shasum -a 256 "$apk"
# After this the trap finds no build to end.
[[ -z "${build:-}" ]] || node tools/build-line.mjs finish "$build" ok "$("$tools/aapt" dump badging "$apk" | sed -n "s/^package:.* versionCode='\([0-9]*\)'.*/\1/p")" "$(shasum -a 256 "$apk" | awk '{print $1}')"
