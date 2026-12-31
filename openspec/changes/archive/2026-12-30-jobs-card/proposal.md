## Why

Background jobs (`pi-jobs`) stand above the message box as terminal text. The owner found it unclear and hid it, but wants to see what runs (2026-12-29).

## What Changes

- A job is one calm line above the message box: its name, its step in words, a ring and the time. Two share one card.
- A tap opens a sheet with the steps and their times, the newest output and Stop.
- How it ended stands there for three minutes, or until he has looked.

Agreed by the owner on 29 December 2026: `design/boards/background-jobs` in `pi-studio-extensions`.

## Capabilities

### New Capabilities

- `background-jobs`: how a chat shows its jobs.

## Impact

- App: `studio/jobs/JobsViews.kt` (new), `ChatDockCards.kt`, `ChatScreen.kt`. Needs `pi-jobs` with `jobsLoad`; with an older one the line is drawn and the sheet shows what the line says.
