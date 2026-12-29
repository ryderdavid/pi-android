## Why

The crew (`assistant-crew`) can only be changed in files on the Mac. On 28 December 2026 the owner asked for a menu area where he can adjust the team, reached from a bottom tab bar in the assistant's part of the app.

## What Changes

- The assistant's part gets a tab bar: his chat, Team and Feed.
- Team shows everybody in a row. Below it stands, for the chosen one, and can be changed: what goes to it, how it works, what it thinks with, what it remembers, its conversations, and whether it gets work.
- The main way to change somebody is to say what should be different. The assistant's model writes the change, the owner sees the difference and agrees. Every change can be undone.
- Somebody new: the owner picks a character and says what should come to it. The rest is written for him to read first.
- What he changed is kept when the crew is installed again.

## Capabilities

### New Capabilities

- `assistant-team`: seeing and changing the team, and the tabs of the assistant's part.

## Out of Scope

- Giving a specialist more tools. What it may do stays as `assistant-crew` D3 says
- Drawing new characters
- A tab for coding chats

## Impact

`pi-remote-daemon`: `crew-team.ts`, `crew-writer.ts`, routes below `/api/v1/agent/team`. App: `studio/agent`, `studio/team`, `ui/components/PiTabBar.kt`; the feed's view moves from Sessions into its tab. `pi-studio-extensions`: `tools/crew.ts` and three more characters.
