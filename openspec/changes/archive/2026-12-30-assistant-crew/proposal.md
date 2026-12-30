## Why

The owner's assistant does everything in one endless chat. Long research fills that chat, holds up his next message, and every subject shares one set of instructions. He asked on 28 December 2026 for a few specialists that the assistant hands work to: each with its own character and instructions, in a small side conversation that he can step into, and that reports back.

## What Changes

- A roster of specialists, kept on the Mac beside the assistant. Each has a name, a role, instructions and artwork of its own.
- The assistant hands work over with a written brief and goes on at once. The side conversation is a real Pi chat with its own folder.
- Under his message stands a row with the specialist's character, the title and how it stands. A press opens the side conversation, where the owner can read, write, answer and stop.
- What the specialist found comes back into the assistant's chat under the specialist's own face. When the assistant has something left to do with it, he goes on by himself.
- A small decision model suggests who a new subject belongs to. The assistant decides. Without that model he decides alone.
- The assistant's page lists the crew and the latest side conversations.

## Capabilities

### New Capabilities

- `assistant-crew`: roster, handing over, the side conversation, reporting back, what a specialist may do, and how all of it is shown.

## Out of Scope

- Sending, paying, signing in, the browser, routines and coding sessions for a specialist. These stay with the assistant
- Bank connections. The role for money exists and says that it has no account data yet
- Specialists that talk with each other, or that start others
- Making or editing specialists in the app

## Impact

- `pi-remote-daemon`: new `crew.ts`, `crew-view.ts`, `crew-tools.ts`, `crew-router.ts`; routes below `/api/v1/agent/crew`; artwork by name.
- App: `studio/agent`: rows, the side conversation, the crew on his page.
- `~/Code/pi-studio-extensions` (private): the rule for the new tool, the owner's words in a brief, and the owner's own roster with its instructions. This repository is public, so neither names, instructions nor artwork of his crew are in it.
