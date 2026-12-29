## Context

Build 125 discards every response with loading=true. A fast HTTP response alone is insufficient.

## Decisions

Separate the first read of active plans from Git and Beads. While evidence loads, mark preliminary rows incomplete, without build or sign-off authority. Publish completed projects independently. Refresh chat/attention links without repeating repository scans. Keep successful snapshots readable when a later scan is slow or fails. Limit concurrency, bound expensive Git work, and give recently released projects priority. Preserve stable revisions between publications.

## Component inventory

Reuse build 125's existing ChangesState, ChangeLine and incomplete-record handling. No Android changes.

## Risks

A missing scan must not imply a closed change, clear a pending request or authorize stale actions. Test using delayed dependencies, errors, concurrency and a read-only timing run on this Mac.
