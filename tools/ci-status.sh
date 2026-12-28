#!/bin/bash
# The last finished CI runs of main, without waiting. Exits 1 when one of them failed (openspec faster-releases D3).
set -euo pipefail
cd "$(dirname "$0")/.."
# gh would otherwise pick the upstream repository.
repo="$(sed -E 's#^.*github\.com[:/]##; s#\.git$##' <<< "$(git remote get-url origin)")"
bad=0
for workflow in ci.yml apk.yml; do
  # A run that a newer push replaced says nothing.
  if ! last="$(gh run list --repo "$repo" --workflow "$workflow" --branch main --status completed --limit 20 --json databaseId,conclusion,headSha,updatedAt,displayTitle \
      -q '[.[] | select(.conclusion != "cancelled" and .conclusion != "skipped")][0] // empty | [.conclusion, .headSha[0:8], .databaseId, .updatedAt, .displayTitle[0:70]] | @tsv' 2>/dev/null)"; then
    echo "CI $workflow: its state could not be read"; continue
  fi
  [[ -n "$last" ]] || { echo "CI $workflow: no finished run"; continue; }
  IFS=$'\t' read -r conclusion sha id at title <<< "$last"
  if [[ "$conclusion" == success ]]; then echo "CI $workflow: passed, $sha ($at)"
  else bad=1; echo "CI $workflow: $conclusion, $sha ($at) $title"; echo "  gh run view $id --repo $repo --log-failed"; fi
done
exit $bad
