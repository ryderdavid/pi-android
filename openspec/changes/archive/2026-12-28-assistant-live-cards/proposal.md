## Why

`run-assistant-on-pi` took for granted that spaces, the feed and live cards work for the assistant because he is a Pi chat. They don't: his package list leaves `pi-spaces` and `pi-feed` out, and his screen turns down the calls with which a card loads and saves its data. So "Check now" on a routine and "I sent it" on a draft do nothing there either.

## What Changes

- The daemon passes a card's call to the assistant's process and gives back the answer. The app uses it.
- `pi-spaces` and `pi-feed` belong to the assistant's packages (`tools/assistant.ts` in `pi-studio-extensions`).
- The short name of a space is not shown while he is still writing.

## Capabilities

### Modified Capabilities
- `agent-cards`: cards that load and save by themselves.

## Out of Scope

- A page for the feed. He is asked for it, or `/feed` lists it.
- Bringing over spaces or feed items of coding chats: his are his own (`run-assistant-on-pi` D2).
- Rakazo as the agent: it has no functions a card could call.

## Impact

`agent-routes.ts`, `agent-link.ts`, `assistant-link.ts`, `StudioApi.kt`, `AgentStore.kt`; `tools/assistant.ts` in `pi-studio-extensions`. It needs a daemon release, an app build and a new copy of his packages, each with the owner's yes.
