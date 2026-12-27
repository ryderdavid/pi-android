> Plan only, from reading code. Nothing was installed or run. Section 1 of `tasks.md` holds the owner's decisions; no work starts before them.

## Why

The owner's personal agent runs on Rakazo. It works, but it cannot load Pi extensions, and its direction is set by a company. He wants an assistant he can extend himself, that also benefits from existing Pi extensions, and that finishes its work after a crash.

Pi Durable is the engine for that. It is only an engine, so the assistant is built on **Pots** (`pi-durable-bot`, MIT), which adds what an assistant needs around it: schedules, memory, helpers, a screen, MCP and chat channels.

Only the assistant moves. Coding chats and Pi Studio's own chats stay on standard Pi.

## What Changes

- Pots runs all the time in a Linux VM of its own on the Mac, with its own screen, pinned to one version.
- Pi Studio talks to it through a connector, `pi-agent-pots`, built on the contract of `add-agent-connectors`. Chat, questions, notifications and the character stay as they are.
- Spaces, outbox and feed reach it over MCP, through `share-assistant-cores` (`~/Code/pi-studio-extensions`). Pots needs no change for that.
- Mail in the owner's name can leave only through the outbox, after he approved that exact text.
- A small, separate set of patches lets Pots load extensions written for Pi Durable, and ordinary Pi extensions through an adapter. The same patches add a way to stop its main work.
- Instructions, notes and tools move over from Rakazo. Rakazo stays installed as the way back, and for purchases.

## Capabilities

### New Capabilities

- `durable-assistant`: how the assistant runs, what it may reach, what needs the owner's yes, and how it replaces the present one.
- `pots-connector`: the connection between Pi Studio and Pots.
- `assistant-extensions`: loading extensions into the assistant.

### Modified Capabilities

- (none)

## Depends on

- `add-agent-connectors` (here, paused): the contract, the connector host and the app's side of it. Needed from section 4 on.
- `share-assistant-cores` (`~/Code/pi-studio-extensions`, not started): sections 1 and 2. It changes in one point, its D8: the outbox also sends (D6 here).

This change copies nothing from either. If the owner chooses it, `offer-hermes-agent` is no longer needed.

## Out of Scope

- Moving coding chats to Pi Durable
- Payments and cards. The tools for them depend on Rakazo's own vault and browser
- The assistant's live screen inside the chat. Its screen opens as a page (D9)
- A desktop app and several assistants. D3 and D4 keep both possible
- Moving the old conversation. It stays readable in Rakazo
- `pi-routines` and `pi-activity`. Pots has schedules and a record of its own; both packages stay with Pi chats
- Opening issues or pull requests at Pots, Pi or the adapter

## Impact

- `~/Code/pi-studio-extensions`: new `packages/pi-agent-pots` (connector and channel). This change is its only plan.
- A new private repository for the installation: VM, pinned version, patches, settings, backup. Created only after the owner agrees.
- Here: only what the trial shows to be missing in the connector contract, for every connector.
- On the Mac: one VM (about 4 CPUs, 8 GB of memory, 60 GB on the fast drive) and one login service. Each with the owner's approval.
