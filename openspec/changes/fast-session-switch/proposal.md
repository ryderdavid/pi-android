# Proposal

## Why

Opening another conversation is slow (pia-2cv). In the owner's log of 2026-12-22 a tap on a live session waited 1.3 s and 2.0 s in one step: reading the session's state. That reply carries the whole conversation twice, which is 7 MB and 19 MB for two of that evening's sessions. The app then ignores those messages and fetches up to 240 entries again. The screen changes only after the Mac has answered.

## What Changes

- Reading a session's state to attach to it no longer includes its messages.
- A conversation opens on its newest entries; the previous page follows in the background.
- A tap on a session shows that conversation's chat at once: its last known rows if the phone has them, otherwise a loading mark. Input is held for it, as for a new chat.

## Capabilities

### New Capabilities

- `session-opening`: What the owner sees while a conversation opens, and what is loaded for it.

### Modified Capabilities

None.

## Impact

The daemon's history route takes an optional `messages=0`. Old phones and old daemons keep working: the parameter is ignored or absent. App: transport, history replay, the fresh-chat marker and the session list's open action.
