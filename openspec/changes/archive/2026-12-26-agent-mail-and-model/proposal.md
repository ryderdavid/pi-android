## Why

The owner's agent goes through his mail, but the only mail card (`Triage`) leads with subject lines and asks for a filing decision. The owner needs what is asked of him, by when, and the mail's own words. The agent also runs on a local model only; a cloud model can be chosen in Rakazo alone, where it stays on until somebody remembers it.

## What Changes

Version A of `design/boards/agent-mail-and-model` (revision 5), chosen by the owner on 2026-12-25.

- A card lists the important mail: what to do first, then who and by when. One mail is open at a time, with a quote, and can be answered, put off, marked done or dropped. What was left out can be looked at.
- The message box has a small mark that opens a model picker where the keyboard was. A cloud model is used for one reply unless the owner says to stay.
- While a message goes or will go to the cloud, the message box says so.
- The Mac switches the model in Rakazo, and back when the reply has ended.
- The agent's page has a lasting setting for what he thinks with. A cloud model set there shows as a small cloud in the message box, without a line.

## Capabilities

### New Capabilities
- `agent-model`: which model the agent uses, for one reply or until switched back.

### Modified Capabilities
- `agent-cards`: the mail card.

## Out of Scope

- Enforcing approval of mail sent from the owner's Fastmail, which needs a token that cannot send
- Choosing the thinking level, other agents' models or the model of routines
- Changing the model of a reply that is already being written
- Attaching or reading mail in the app

## Impact

- Daemon: new `agent-model.ts`; `rakazo.ts`, `agent-link.ts`, `agent-routes.ts`, `agent-cards.ts` (version 5), `a2ui-catalog.ts`, tests and the contract suite.
- App: `studio/agent/`, `ui/a2ui/` and `PiChatCatalog.kt`. An older app sends without a model; with an older daemon the mark is not shown.
- The Mac keeps the choice in a new private file; `agent.json` and `agent-state.json` are unchanged, because older daemons read them.
