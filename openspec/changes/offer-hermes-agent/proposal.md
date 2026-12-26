## Why

The personal agent in Pi Studio works only with Rakazo. Someone who runs Hermes has a comparable assistant on the same Mac, with an ongoing chat, scheduled work and memory, but cannot use it here. Rakazo should stay the default and Hermes should be a choice.

## What Changes

- The setup command on the Mac asks which service runs the personal agent: Rakazo (default) or Hermes. One is active at a time. An existing Rakazo setup keeps working without any action.
- With Hermes, the same pill, chat, cards, questions, approvals, notifications and character show the Hermes agent's ongoing "Bot Chat".
- The daemon connects to Hermes through its local control socket. There is no password or key to store.
- Switching keeps both setups and both conversations. A draft or unsent message stays with the agent it was written for.
- The app names the active service in its texts, and leaves out what that service cannot do instead of showing "Unavailable".

## Capabilities

### New Capabilities
- `agent-service`: choosing the service, connecting to Hermes, switching, and showing only what the service offers.

### Modified Capabilities
- `agent-chat`: permission stays with whichever service runs the agent.

## Out of Scope

- Two personal agents at once, and switching from the phone
- Moving conversations, notes, routines or app connections between services
- Hermes's live screen: Hermes offers one only on Linux hosts, not on a Mac
- Clearing the Hermes chat, attachments, voice, group chats and other Hermes sessions
- Installing, updating, starting or changing the permissions of Hermes
- Hermes on another machine

## Impact

- Daemon: the types the phone receives move out of `rakazo.ts`; `agent-link.ts` works against a small service interface; new `hermes.ts`; `agent-config.ts`, `agent-cards.ts`, `agent-routes.ts` and `agent-setup.ts` learn the choice.
- App: texts in `studio/agent/`, page rows, and drafts and unsent messages kept per agent.
- An older app works with a new daemon, but says "Rakazo" in its texts. An older daemon ignores the new settings file and shows Rakazo if that is set up.
