> Paused on 2026-12-25 until a two-week comparison of the agent services is decided. Do not start it before then.

## Why

The personal agent can only be a Rakazo agent, because the Mac daemon contains the Rakazo connection. The owner wants his agent to be driven by any service that somebody writes a connector for, without changing Pi Studio each time.

## What Changes

- An agent service is added by a **connector**: a program inside a normal Pi package, declared in its `package.json`. Any number can be installed; one is active.
- The daemon runs the active connector as its own process and talks to it through a small documented contract. A connector says what it can do, and the app shows only that.
- The Rakazo connection moves out of the daemon into the package `pi-agent-rakazo`. The owner's agent, conversation, sign-in and character stay as they are, and nothing looks different.
- The setup command lists the installed connectors, and each connector asks its own sign-in questions there.
- An approval also shows "Always allow this tool" when the service offers it, but never for a payment. Today Pi Studio hides it.
- The app names the active service instead of always saying "Rakazo".
- Drafts and unsent messages stay with the agent they were written for. Today they would go to whichever agent is connected.

## Capabilities

### New Capabilities
- `agent-connectors`: finding, setting up, running, switching and limiting connectors.

### Modified Capabilities
- `agent-chat`: permission stays with whichever service runs the agent.
- `studio-daemon-rollout`: a rollout stops if the configured agent would lose its connector.

## Out of Scope

- The Hermes connector (`offer-hermes-agent`, which builds on this)
- Two active agents, and switching or installing from the phone
- A sandbox for connectors, and a catalogue of them
- Live screens other than Rakazo's: the app's viewer is partly built around its page
- A Pi extension that lets a coding chat talk to the agent; the same package can add one later

## Impact

- Daemon: `rakazo.ts` leaves; `agent-link.ts`, `agent-routes.ts`, `agent-config.ts` and `agent-setup.ts` work with any connector; new connector host, contract document and conformance check; `rollout.ts` gains a check.
- `~/Code/pi-studio-extensions`: new `packages/pi-agent-rakazo` with the Rakazo tests and contract suite.
- App: service name in texts, rows by capability, drafts and unsent messages per agent.
- An older app works with the new daemon. An older daemon still finds the Rakazo files it knows.
