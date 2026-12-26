## Context

A Pi extension alone cannot do this. It runs inside a chat's process, so it is absent when no chat is open and present once per open chat. The agent needs exactly one connection that is always up.

Checked on 2026-12-25 with Pi 1.10.0 and Node 24.22 in throwaway directories:

- Pi installs a package that has only a connector, and loads nothing from it into chats.
- A package can carry an extension and a connector side by side.
- `DefaultPackageManager.listConfiguredPackages()` gives every installed package and its folder.
- Node runs a TypeScript connector directly, but refuses TypeScript below `node_modules`, where npm packages live. D3 avoids that.

## Decisions

- **D1 A field in `package.json`.** `"piStudio": {"agentServices": [{"id": "rakazo", "name": "Rakazo", "entry": "./service/main.ts", "contract": 1}]}`. Pi ignores it. Installing, updating and removing stay with `pi install` and its relatives.
- **D2 A separate process, JSON lines on stdin and stdout.** A crash or hang cannot take the daemon and its chats down, a connector needs no code from the daemon, and it could be written in another language later. The daemon restarts it with growing pauses. It gets a reduced environment without the daemon's token. What it writes to stderr is counted, never logged, since it can hold private text.
- **D3 The daemon runs a pinned copy.** Setup copies the package into the daemon's private folder, installs its runtime dependencies without install scripts, checks it (D9) and makes it read-only. Local packages run from their working folder, so without a copy a half-finished edit would reach the live agent. Updating means running setup with `--update`; the previous copy stays for `--rollback`.
- **D4 Who does what.**

| Connector | Daemon |
|---|---|
| Sign-in, connection to the service, its version | Which connector is active; its settings and secret in owner-only files |
| Turning the service's data into the contract's messages | Checking every message against a list of known fields, then sending it to the phone |
| Sending, stopping, answering, marking as read | Which answers are allowed, and that a card is still waiting |
| Reading and writing the agent's instructions | The text about cards, receipts, and the hours read from the instructions |
| Reporting that work started, stopped or failed | Mood, notifications, "stopped" and "failed" lines, celebration of long work |

- **D5 The contract, version 1.** Required: `start`, `state` (the newest messages, what is waiting, what is running), `live` (text being written), `older`, `send`, `stop`, `answer`. Optional, each named in `start`: `seen`, `clear`, `instructions`, `computer`, and the page rows `checkIns`, `work`, `notes`, `files`, `approvals`. The connector sends whole states, so a lost or repeated one does no harm. An unknown kind of block is shown by its label.
- **D6 Sending once.** The phone's message id goes to the connector. It must hand the message over at most once per id, also after a restart, or say that it cannot tell. The daemon then marks the message as uncertain and does not repeat it.
- **D7 Approvals stay narrow.** The daemon passes on only `allow` or `deny`, only for a card in the current state, together with that card's action id. The contract has no wider answer. Secrets are only named, never asked for.
- **D8 Setup asks through the contract.** In setup mode the connector sends questions (text, hidden text, choice, notice to confirm), the setup command shows them and returns the answers. The result is settings, a secret and a summary. The active agent changes only after the new one has connected.
- **D9 A conformance check.** `scripts/agent-connector-check.ts DIR` runs a connector against the contract with the connector's own fake service: order, repeated sends, stale answers, restart, bad input, secrets in output. Setup runs the quick part. A minimal example connector in the tests keeps the contract honest until Hermes exists.
- **D10 Rakazo keeps its files.** Rakazo's settings and session stay in `agent.json` and `agent-session.json`, so a rollback to an older daemon works without signing in. Other connectors get `agent-services/<id>/`. A new `agent-service.json` names the active one; without it, an existing `agent.json` means Rakazo.
- **D11 No built-in fallback.** Two Rakazo paths would have to be kept equal. Instead the rollout refuses to switch when an agent is configured but no working copy of its connector is in place. The previous daemon still contains the old path.
- **D12 Two daemons during a rollout.** Both run their own copy of the connector for a while, as both hold a connection today. Nothing in the contract may assume that it is the only client.
- **D13 Drafts and unsent messages are stored per agent on the phone.** What exists at the update is assigned to the agent last shown, and is held if that is unknown.
- **D14 The view gains `service {id, name}` and `can [...]`.** Without them the app assumes Rakazo and everything it does today. `canClear` and `screen` stay for older apps.
- **D15 The live screen stays a Rakazo extra.** The daemon accepts a screen address only on the web address the owner set up; the app's viewer keeps its own stricter check.

## Component inventory

| Element | Built from |
|---|---|
| Service name in existing texts | the same `Text`, `PageRow` and notice parts in `studio/agent/` |
| Rows a service does not have | `PageRow` left out; `PiDivider` only between groups that have rows |
| Message whose delivery is uncertain | the existing "Not sent" line under a message in `AgentMessages.kt`, with other words |

No new component.

## Risks

- **A connector is trusted code.** It runs with the owner's account, like any Pi extension. The process boundary and D7 protect against mistakes, not against malice. Setup says so and names the package before the first start.
- **The contract may fit only Rakazo.** The example connector and then Hermes test that. Version 1 is not called stable before Hermes works; until then it may change.
- **Moving working code.** The 30 daemon tests of the agent and the 17 tests against a real Rakazo must pass before and after, changed only where they name the moved files.

## Where it lives

This change is the only plan. The contract, host and app are here; `packages/pi-agent-rakazo` is in `~/Code/pi-studio-extensions`. Packages there may not import each other, so a connector copies nothing and speaks only the documented lines.
