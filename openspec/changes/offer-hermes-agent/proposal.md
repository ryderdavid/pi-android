> Paused on 2026-12-25 until a two-week comparison of the agent services is decided. Do not start it before then.

## Why

Someone who runs Hermes has an assistant on the same Mac with an ongoing chat, scheduled work and memory, but cannot use it as the personal agent in Pi Studio. Hermes should be a choice beside Rakazo. As the second connector it also shows whether the contract of `add-agent-connectors` really fits more than one service.

**Depends on `add-agent-connectors`**, which brings the contract, setup, switching, service names in the app, and drafts per agent.

## What Changes

- A new package `pi-agent-hermes` connects the personal agent to a Hermes profile's ongoing "Bot Chat", with the same pill, chat, cards, questions, approvals, notifications and character.
- It connects through Hermes's local control socket. There is no password or key to store.
- Setup shows which actions Hermes would take without asking, before connecting.
- Rakazo stays the owner's agent unless he switches.

## Capabilities

### New Capabilities
- `hermes-connector`: connecting to Hermes, its conversation, approvals, instructions and page.

### Modified Capabilities
- (none)

## Out of Scope

- Moving conversations, notes, routines or app connections between services
- Hermes's live screen: Hermes offers one only on Linux hosts, not on a Mac
- Clearing the Hermes chat, attachments, voice, group chats and other Hermes sessions
- Installing, updating, starting or changing the permissions of Hermes
- Hermes on another machine

## Impact

- `~/Code/pi-studio-extensions`: new `packages/pi-agent-hermes`. This change is its only plan.
- Pi Studio: no Hermes code. Only what the trial shows to be missing in the contract, which is then changed there for every connector.
