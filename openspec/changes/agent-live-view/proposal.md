## Why

The agent works in a real browser on his own computer. The owner cannot see it in Pi Studio: "His computer" opens Rakazo, and so does a request for help, such as a CAPTCHA or a sign-in. Purchases need both: watching what he does, and a quick way to step in.

## What Changes

- "His computer" shows the live screen inside Pi Studio. It wakes the computer if it sleeps.
- **Take control** lets the owner tap and type there. **Hand back** returns it to the agent.
- When the agent asks for help on his screen, the chat shows what he needs and a button that opens it. **I'm done** or **Skip** lets him go on.

## Capabilities

### New Capabilities

- `agent-computer`: watching the agent's screen, taking control, and answering a request for help.

### Modified Capabilities

- (none)

## Out of Scope

- Buying. Rakazo has a Link wallet that is switched on in its own configuration.
- His terminal and files, repairing his computer, and recording what the owner does.
- More than one agent.

## Impact

- `pi-remote-daemon`: six Rakazo calls, five routes and one field in the agent's view. Needs a daemon rollout.
- App: a screen layer, a card and one row that no longer leaves the app. Needs an app build. No new library.
- The phone must reach Rakazo's web address, as it does today when it opens Rakazo.
