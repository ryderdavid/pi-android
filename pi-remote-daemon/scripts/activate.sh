#!/bin/bash
# Point the stable "current" link at one release, for the LaunchAgent to start at login.
#
#   scripts/activate.sh <release-dir>
#
# The link lives next to the releases directory: ~/.local/share/pi-remote-daemon/current.
# It is replaced atomically. Node resolves the link to the real release path when a
# process starts, so re-pointing it never changes a daemon or relay that is already
# running. The target must be a release built by scripts/release.sh (it has
# RELEASE.json); a working checkout is refused.
set -euo pipefail
umask 077
release="${1:?usage: scripts/activate.sh <release-dir>}"
release="$(cd "$release" && pwd -P)"
releases="${PI_DAEMON_RELEASES:-$HOME/.local/share/pi-remote-daemon/releases}"
releases="$(mkdir -p "$releases" && cd "$releases" && pwd -P)"
if [[ "$(dirname "$release")" != "$releases" || ! -f "$release/RELEASE.json" ]]; then
  echo "$release is not a release in $releases (no RELEASE.json). No changes made." >&2
  exit 1
fi
if git -C "$release" rev-parse --git-dir >/dev/null 2>&1; then
  echo "$release is inside a Git checkout. No changes made." >&2
  exit 1
fi
link="$(dirname "$releases")/current"
node -e '
  const fs = require("node:fs"), [target, link] = process.argv.slice(1)
  const tmp = link + ".tmp-" + process.pid
  fs.symlinkSync(target, tmp)
  fs.renameSync(tmp, link)
' "$release" "$link"
echo "$link -> $release"
