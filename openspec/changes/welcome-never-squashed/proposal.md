# Proposal

## Why

The empty-chat welcome is a centred column squeezed between the top bar and the composer. With the keyboard open, images attached or a long draft, Compose shrinks its children: the π emblem becomes a flat pill and the folder row is crushed until its text is only dots (pia-j6r, owner screenshots 2026-12-20 and 2026-12-21).

## What Changes

- Every piece of the welcome (emblem, greeting, folder row, quick row) is drawn at its full natural height or not at all.
- When space is short, whole pieces are left out in a fixed order: quick row, emblem, greeting, folder row.

## Capabilities

### New Capabilities

- `chat-welcome`: How the empty-chat welcome fits the space it is given.

### Modified Capabilities

None.

## Impact

`ChatScreenComponents.kt` and `StudioMode.kt` only. No engine, daemon or settings change.
