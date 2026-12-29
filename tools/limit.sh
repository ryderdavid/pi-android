#!/bin/bash
# Runs one step with a time limit, says what it is for, and ends it with everything it started when the time is up.
#   tools/limit.sh <seconds> "<what this checks>" <command...>      exit 124: it ran out of time
# macOS has no `timeout`. The output goes through a file, so a process that is left behind cannot hold the caller up.
seconds="$1"; what="$2"; shift 2
out="$(mktemp)"; began=$SECONDS
echo "> $what (at most ${seconds}s)"
set -m
"$@" > "$out" 2>&1 < /dev/null & pid=$!
set +m
while kill -0 "$pid" 2>/dev/null && (( SECONDS - began < seconds )); do sleep 0.2; done
if kill -0 "$pid" 2>/dev/null; then
  kill -TERM -- "-$pid" 2>/dev/null; sleep 1; kill -KILL -- "-$pid" 2>/dev/null; code=124
else wait "$pid"; code=$?; fi
tail -n "${LIMIT_LINES:-40}" "$out"; rm -f "$out"
(( code == 124 )) && echo "< stopped: not finished after ${seconds}s" || echo "< $((SECONDS - began))s, exit $code"
exit $code
