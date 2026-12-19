#!/bin/bash
# Roll out a daemon release and retire old daemons. See scripts/rollout.ts.
set -euo pipefail
umask 077
cd "$(dirname "$0")/.."
exec "${PI_DAEMON_NODE:-node}" scripts/rollout.ts "$@"
