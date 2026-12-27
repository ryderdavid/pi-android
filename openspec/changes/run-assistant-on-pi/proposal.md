> Plan only, from reading code. Nothing was installed or run. Replaces `move-assistant-to-pi-durable` (Pots), which stays in the git history.

## Why

The owner's personal agent runs on Rakazo. It cannot load Pi extensions, and a company sets its direction. Standard Pi already has what matters most to him: his own packages and cards, other people's extensions, a real Stop, and Pi Studio as its app.

What standard Pi lacks for this is known and limited: a chat that is always open, continuing work that was cut off, a computer of its own with a live screen, approvals that fit an assistant, and purchases. Rakazo's code shows how each is done, and its licence (Apache 2.0) allows using it. So all of it is built here, and Rakazo is switched off completely.

## What Changes

- The assistant is a normal Pi chat with its own settings, tools and instructions. The Mac daemon keeps it open all the time.
- Work that was cut off by a crash or restart is taken up again by itself, without repeating a payment or a message.
- Its commands, files and browser are in a Linux computer of its own. It cannot run anything on the Mac.
- Its screen is shown live in Pi Studio, and the owner can take over, as today.
- It asks before anything that sends, pays, signs in or deletes. For the rest a second model checks whether the action fits what the owner asked, and asks when unsure.
- It buys through the owner's Link wallet, once or as a subscription. A spending limit is optional and off by default.
- Mail in the owner's name leaves only after he approved that exact text.
- It can read an answer aloud and hold a spoken conversation, with the owner's ElevenLabs account.
- Its instructions, memory, tools and scheduled check move over. Then Rakazo is stopped, and removed after 30 days.

## Capabilities

### New Capabilities

- `resident-assistant`: always open, continues by itself, kept to its own computer, and how it replaces the present one.
- `assistant-approvals`: what needs the owner's yes, and what the second check decides.
- `assistant-purchases`: buying through the wallet.
- `assistant-voice`: listening to answers and talking with the assistant.

### Modified Capabilities

- `agent-computer`: the same screen, now from the assistant's own computer instead of Rakazo's.

## Out of Scope

- Changing Pi itself. Everything here uses its public extension points
- Several assistants at once, and a desktop app. Nothing here prevents either
- Rakazo's cloud computers, organizations, phone calls, chat apps, web pages and its mail address for the agent. Its data shows no use of them
- Moving the old conversation into the new chat. It is exported before Rakazo is removed

## Impact

- `~/Code/pi-studio-extensions` (private): new packages `pi-assistant` (continuing, approvals), `pi-computer` (computer, tools in it, browser, screen) and `pi-wallet` (purchases). `pi-outbox` gets a sender. The work there gets its own change in that repository, which points here.
- Daemon: keeps the assistant's chat open and passes on its screen. The Rakazo connection leaves at the end.
- App: he keeps his own screen, character and page exactly as they were. The daemon feeds them from this Pi chat instead of from Rakazo. Coding chats and their list do not change. For talking it needs the microphone permission.
- On the Mac: one Linux VM on the fast drive, which takes the place of Rakazo's.
- `add-agent-connectors` and `offer-hermes-agent` are not needed for this. Both stay paused until the owner closes them.
