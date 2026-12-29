# A session keeps its chat

## Why

A daemon from before roll98 finds a record by worktree alone. When a second chat in that worktree ends, it writes that chat into the record, and newer daemons take the entry over. The row then leads to the wrong chat, and the right one can no longer report.

## What Changes

- What an older daemon says of a session is ignored when it is about another chat than the one recorded

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `assistant-coding-sessions`: a session keeps its chat

## Impact

`coding-sessions.ts`. It needs a daemon rollout.
