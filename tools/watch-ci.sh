#!/bin/bash
# Wait for a commit's CI run and print each job as it finishes. Usage: tools/watch-ci.sh [commit]
# Exits 0 when the run succeeded, 1 when it did not, 2 when there is none or it takes over 40 minutes.
set -euo pipefail
cd "$(dirname "$0")/.."
# gh would otherwise pick the upstream repository.
url="$(git remote get-url origin)"
repo="$(sed -E 's#^.*github\.com[:/]##; s#\.git$##' <<< "$url")"
sha="$(git rev-parse "${1:-HEAD}")"
id=""
for _ in 1 2 3 4 5 6 7 8; do
  id="$(gh run list --repo "$repo" --workflow ci.yml --commit "$sha" --limit 1 --json databaseId -q '.[0].databaseId // empty' || true)"
  [[ -n "$id" ]] && break
  sleep 10
done
[[ -n "$id" ]] || { echo "No CI run for ${sha:0:8} (changes to Markdown alone start none)"; exit 2; }
echo "CI run $id for ${sha:0:8}"
seen=$'\n'
end=$((SECONDS + 2400))
while ((SECONDS < end)); do
  # One failed request is not a failed run.
  if report="$(gh run view "$id" --repo "$repo" --json status,conclusion,jobs -q '(.jobs[] | select(.status == "completed")
      | "\(.name): \(.conclusion), \((.completedAt | fromdate) - (.startedAt | fromdate)) s"), "run \(.status) \(.conclusion)"')"; then
    while IFS= read -r line; do
      [[ "$line" == "run "* || "$seen" == *$'\n'"$line"$'\n'* ]] && continue
      echo "$(date +%H:%M:%S) $line"
      seen+="$line"$'\n'
    done <<< "$report"
    case "${report##*$'\n'}" in
      "run completed success") echo "CI passed"; exit 0 ;;
      "run completed "*) echo "CI did not pass: gh run view $id --repo $repo --log-failed"; exit 1 ;;
    esac
  fi
  sleep 15
done
echo "Still running after 40 minutes"
exit 2
