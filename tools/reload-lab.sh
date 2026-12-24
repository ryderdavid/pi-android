#!/bin/bash
# Mac side of ReloadedChatLiveTest: continues the chat that says "hello phone" from a second Pi
# (openspec redraw-reloaded-chat). Usage: tools/reload-lab.sh <idea-lab root> [message]
set -euo pipefail
ROOT=$1; MESSAGE=${2:-from the desktop}
PI=$(cd "$(dirname "$0")/.." && pwd)/build/pi-contract/node_modules/@earendil-works/pi-coding-agent
for _ in $(seq 180); do
  FILE=$(grep -rl --include='*.jsonl' 'hello phone' "$ROOT/agent/sessions" 2>/dev/null | head -1 || true)
  [ -n "$FILE" ] && grep -q '"role":"assistant"' "$FILE" && break
  sleep 1
done
sleep 4 # the phone's copy keeps its lock for a moment after a reply
cd "$ROOT/code/reader"
env -u PI_STUDIO_CODE_ROOT PI_CODING_AGENT_DIR="$ROOT/agent" PI_OFFLINE=1 node "$PI/dist/cli.js" -p --session "$FILE" "$MESSAGE" < /dev/null
