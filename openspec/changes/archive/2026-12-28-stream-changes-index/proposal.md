## Why

On roll99 the app stays on Reading projects while a Mac with 267 worktrees checks every branch. Even a second read can be blocked by a new refresh.

## What Changes

Publish usable snapshots as projects become available, retain them during refresh, and keep expensive Git work away from the first read. Fix this for the already installed client.

## Capabilities

### Modified Capabilities
- change-tracking: incremental, bounded first load and refresh (pia-vnc.8).

## Impact

Mac daemon only. No release or install permission changes.
