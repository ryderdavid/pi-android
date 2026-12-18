#!/bin/bash
# Installs the LaunchAgent that starts the daemon at login. It runs the release that
# ~/.local/share/pi-remote-daemon/current points to (see scripts/release.sh and
# scripts/activate.sh), never this checkout. --print-plist prints the plist and changes nothing.
set -euo pipefail
umask 077
cd "$(dirname "$0")/.."
current="${PI_DAEMON_CURRENT:-$HOME/.local/share/pi-remote-daemon/current}"
root="$current/pi-remote-daemon"
print_only=false
[[ "${1:-}" == --print-plist ]] && { print_only=true; shift; }
if [[ ! -f "$current/RELEASE.json" || ! -f "$root/src/main.ts" ]]; then
  echo "No active release at $current. Build one with scripts/release.sh and point to it with scripts/activate.sh." >&2
  exit 1
fi
label=com.pi.remote-daemon
launch_dir="$HOME/Library/LaunchAgents"
config="$HOME/.config/pi-remote-daemon"
plist="$launch_dir/$label.plist"
node_path="$(command -v node)"
if [[ "$("$node_path" -p 'process.versions.node.split(".")[0]')" != 24 ]]; then
  echo 'Use Node 24 to install this agent.' >&2
  exit 1
fi
if ! $print_only; then
if [[ -e "$plist" || -L "$plist" ]] || launchctl print "gui/$UID/$label" >/dev/null 2>&1; then
  echo 'Launch agent already exists. No changes made.' >&2
  exit 1
fi
if lsof -nP -iTCP:4173 -sTCP:LISTEN >/dev/null; then
  echo 'Loopback port in use. No changes made.' >&2
  exit 1
fi
mkdir -p "$launch_dir"
if [[ ! -e "$config/config.json" ]]; then "$node_path" scripts/setup.ts "$@"; fi
"$node_path" --input-type=module -e 'import {loadConfig} from "./src/config.ts"; loadConfig()'
fi
target="$plist"; $print_only && target=/dev/stdout
python3 - "$node_path" "$root" "$target" "$config" "$label" <<'PY'
from pathlib import Path
import plistlib,sys
node,root,plist,config,label=sys.argv[1:]
env={'PATH':str(Path(node).parent)+':'+str(Path.home() / '.local/bin')+':/opt/homebrew/bin:/usr/local/bin:/usr/bin:/bin:/usr/sbin:/sbin',
     'HOME':str(Path.home()),'NODE_ENV':'production','PI_SKIP_VERSION_CHECK':'1'}
with open(plist,'wb' if plist=='/dev/stdout' else 'xb') as f:
    plistlib.dump(dict(Label=label, ProgramArguments=[node,root+'/src/main.ts'],
        WorkingDirectory=root,EnvironmentVariables=env,RunAtLoad=True,
        KeepAlive=True,ThrottleInterval=15,Umask=0o077,
        StandardOutPath=config+'/stdout.log',StandardErrorPath=config+'/stderr.log'),f)
PY
$print_only && exit 0
plutil -lint "$plist"
launchctl bootstrap "gui/$UID" "$plist"
