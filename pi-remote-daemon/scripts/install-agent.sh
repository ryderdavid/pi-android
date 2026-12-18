#!/bin/bash
set -euo pipefail
umask 077
cd "$(dirname "$0")/.."
root="$PWD"
label=com.pi.remote-daemon
launch_dir="$HOME/Library/LaunchAgents"
config="$HOME/.config/pi-remote-daemon"
plist="$launch_dir/$label.plist"
node_path="$(command -v node)"
if [[ "$("$node_path" -p 'process.versions.node.split(".")[0]')" != 24 ]]; then
  echo 'Use Node 24 to install this agent.' >&2
  exit 1
fi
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
python3 - "$node_path" "$root" "$plist" "$config" "$label" <<'PY'
from pathlib import Path
import plistlib,sys
node,root,plist,config,label=sys.argv[1:]
env={'PATH':str(Path(node).parent)+':'+str(Path.home() / '.local/bin')+':/opt/homebrew/bin:/usr/local/bin:/usr/bin:/bin:/usr/sbin:/sbin',
     'HOME':str(Path.home()),'NODE_ENV':'production','PI_SKIP_VERSION_CHECK':'1'}
with open(plist,'xb') as f:
    plistlib.dump(dict(Label=label, ProgramArguments=[node,root+'/src/main.ts'],
        WorkingDirectory=root,EnvironmentVariables=env,RunAtLoad=True,
        KeepAlive=True,ThrottleInterval=15,Umask=0o077,
        StandardOutPath=config+'/stdout.log',StandardErrorPath=config+'/stderr.log'),f)
PY
plutil -lint "$plist"
launchctl bootstrap "gui/$UID" "$plist"
