#!/bin/bash
# Build a read-only release of the daemon at one commit, for launchd to run.
#
#   scripts/release.sh <git-ref> [releases-dir]
#
# The daemon reads files from its own tree every time it starts a Pi session
# (the sdk-host bundle, the knowledge extension, the A2UI catalog and the
# Fastmail helper). Running it from a developer checkout means a branch switch
# or pull changes what live daemons spawn. A release is a copy of one commit,
# taken with git archive (never the working tree), with production
# dependencies installed, checked, and then made read-only. Every rolling job
# and the LaunchAgent point at their own release directory, so deploying a new
# one never changes an older process.
set -euo pipefail
umask 077

ref="${1:?usage: scripts/release.sh <git-ref> [releases-dir]}"
repo="$(cd "$(dirname "$0")/../.." && pwd)"
releases="${2:-${PI_DAEMON_RELEASES:-$HOME/.local/share/pi-remote-daemon/releases}}"
node_path="${PI_DAEMON_NODE:-$(command -v node)}"

if [[ "$("$node_path" -p 'process.versions.node.split(".")[0]')" != 24 ]]; then
  echo "Use Node 24 (set PI_DAEMON_NODE). $node_path is $("$node_path" -v)." >&2
  exit 1
fi

commit="$(git -C "$repo" rev-parse --verify "$ref^{commit}")"
dest="$releases/${commit:0:12}"
if [[ -e "$dest" ]]; then
  echo "Release $dest already exists. No changes made." >&2
  exit 1
fi

mkdir -p "$releases"
tmp="$(mktemp -d "$releases/.building-${commit:0:12}.XXXXXX")"
trap 'chmod -R u+w "$tmp" 2>/dev/null; rm -rf "$tmp"' EXIT

# Keep the repository layout: src/session.ts and src/a2ui-catalog.ts resolve
# these files relative to themselves.
runtime=(
  pi-remote-daemon
  app/src/main/assets/guest/sdk-host/host.bundle.mjs
  app/src/main/assets/page
  app/src/main/assets/pi-extensions/pi-android-bridge/idea.ts
  app/src/main/assets/pi-extensions/pi-android-bridge/location.ts
  docs/design/genui-library/catalog.json
)
git -C "$repo" archive --format=tar "$commit" -- "${runtime[@]}" | tar -x -C "$tmp"
rm -rf "$tmp/pi-remote-daemon/test"

(
  cd "$tmp/pi-remote-daemon"
  PATH="$(dirname "$node_path"):$PATH" npm ci --omit=dev --no-audit --no-fund --loglevel=error
  # npm 11 skips dependency install scripts that are not approved, and node-pty's
  # postinstall is what makes its prebuilt spawn-helper executable. Without the
  # execute bit every Studio terminal fails with "posix_spawnp failed".
  find node_modules/node-pty -type f -name spawn-helper -exec chmod u+x {} +
)

# Smoke check: every runtime file is present, the server loads, a real PTY
# starts and exits, and the A2UI catalog parses.
(
  cd "$tmp/pi-remote-daemon"
  "$node_path" --input-type=module -e '
    import { existsSync } from "node:fs"
    for (const f of ["../app/src/main/assets/guest/sdk-host/host.bundle.mjs",
                     "src/idea-extension.mjs", "scripts/fastmail-connect.py", "../app/src/main/assets/page/chart.js", "assets/roboto.woff2",
                     "scripts/rolling.ts", "src/main.ts"])
      if (!existsSync(f)) throw Error("missing " + f)
    await import("./src/server.ts")
    // The extension every session loads, with the Idea mode core it shares with the app.
    if (typeof (await import("./src/idea-extension.mjs")).default !== "function") throw Error("idea extension")
    const pty = await import("node-pty")
    await new Promise((ok, fail) => {
      const shell = pty.spawn("/bin/sh", ["-c", "exit 0"], {})
      const timer = setTimeout(() => fail(Error("PTY did not exit")), 10000)
      shell.onExit(({ exitCode }) => { clearTimeout(timer); exitCode === 0 ? ok() : fail(Error("PTY exit " + exitCode)) })
    })
    const { loadCatalog } = await import("./src/a2ui-catalog.ts")
    if (!loadCatalog().length) throw Error("empty A2UI catalog")
  '
)

PATH="$(dirname "$node_path"):$PATH" "$node_path" -e '
  const [commit, ref, node] = process.argv.slice(1)
  process.stdout.write(JSON.stringify({ commit, ref, node, nodeVersion: process.version,
    builtAt: new Date().toISOString() }, null, 2) + "\n")
' "$commit" "$ref" "$node_path" > "$tmp/RELEASE.json"

mv "$tmp" "$dest"
trap - EXIT
chmod -R a-w "$dest"
echo "$dest"
