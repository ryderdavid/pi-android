## Why
The owner, 2026-12-28: "when we complete sign off the chat should archive itself after it finishes all post approval tasks". Today a signed-off release ends with a button, and the finished chat stays in the drawer until he taps it.

## What Changes
- When `sign_off finish` has found every issue closed, the change archived and the commits pushed, the chat archives itself once the reply has ended, with the same ten seconds of Undo as every other archive.
- It stays open when something still needs it: the reply asks something or offers a next step, it failed or was stopped, the owner wrote again, the agent named other work in this chat, or a routine watches something here.
- `archive_chat` on its own still asks.

## Impact
- `pi-remote-daemon/src/archive-chat.ts`. No change to the app: it already leaves the chat on this status.
- `pi-sign-off` and `pi-routines` in `~/Code/pi-studio-extensions` (code only; the plan is here).
- Needs a daemon rollout. Without it, or in another client, a sign-off ends as before.
