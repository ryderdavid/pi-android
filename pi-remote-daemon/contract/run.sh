#!/bin/sh
# Runs the contract suite against a fresh Rakazo and removes it afterwards. RAKAZO_CONTRACT_TAG picks the
# release. DOCKER_CONTEXT picks the Docker to use: never the one that runs the owner's own Rakazo.
set -eu
cd "$(dirname "$0")/.."
case "${DOCKER_CONTEXT:-}" in
  "") echo "Set DOCKER_CONTEXT to a Docker that does not run your own Rakazo." >&2; exit 2;;
  colima-rakazo) echo "That Docker runs your own Rakazo." >&2; exit 2;;
esac
port="${RAKAZO_CONTRACT_PORT:-14496}"
compose() { docker compose -f contract/rakazo.compose.yml "$@"; }
compose down -v --remove-orphans >/dev/null 2>&1 || true
trap 'compose down -v --remove-orphans >/dev/null 2>&1' EXIT
compose up -d --quiet-pull
i=0
until curl -sf -m 2 "http://127.0.0.1:$port/health" >/dev/null; do
  i=$((i+1)); [ $i -lt 90 ] || { compose logs --tail 40 api; exit 1; }; sleep 1
done
RAKAZO_CONTRACT_URL="http://127.0.0.1:$port" node --test contract/rakazo.contract.ts
