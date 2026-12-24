## Context

The assistant runs in Rakazo on the Mac, but the owner works in Pi Studio. Without a connection here he must open a second app to read, answer or approve, and he misses messages the assistant sends first.

Impact and constraints: pi-remote-daemon gains a Rakazo module, routes and a live stream. The app gains an agent chat screen, an agent page and a pinned Sessions entry, and extends chat attention and notifications. Normal chats and the phone engine do not change.

## Goals / Non-Goals

Goal: Add the owner's Rakazo assistant to Pi Studio as one ongoing chat at the top of Sessions, with its own minimal screen, live replies, unprompted messages, approvals and an animated character whose page opens when tapped. The Mac daemon holds the Rakazo sign-in and relays everything to the phone.

Non-goals:

- Rakazo blue-green updates, which will reuse the tests from this change
- Fastmail and calendar connections for the assistant
- Enforced quiet hours, because no Rakazo setting for them was found
- Voice messages and calls, including the Talk button drawn on the board
- Attachments, including the Add button drawn on the board: no requirement describes them
- Passwords, codes and other secrets the agent asks for, which are entered in Rakazo
- More than one agent
- Editing models, skills, routines or app connections from Pi Studio
- Installing on the owner's Fold, which needs his request

## Decisions

- The daemon holds the Rakazo session and the phone never receives it, so a lost phone does not expose Rakazo and there is one place to revoke
- Use the connection Rakazo's own apps use for chat, history, unprompted messages and approvals, because the public API covers only tasks started by the caller
- Keep all Rakazo calls and types in one daemon module, because that connection is unofficial and may change with any Rakazo release
- Support Rakazo 0.41.0 and report any other version as untested instead of guessing (see C1)
- Show the agent as its own chat type, not as a Pi session, because Rakazo owns its history, model and tools
- Reuse the existing attention list and Android notifications instead of adding a push service; alerts therefore need the app running in the background and battery saving can delay them
- Follow revision 7 of the owner's private agent-chat board using existing theme colors, type and shapes
- Draw the character at one artwork pixel per screen pixel and slightly smaller while the keyboard is open
- Keep the character artwork and personal content on the Mac because this repository is public; the app downloads and caches the artwork
- Open notes, check-ins, open work and approvals in the app; open files, the computer and all other settings in Rakazo
- Build in a separate worktree because another chat has unfinished changes in this repository

## Corrections from the review (pia-9co.1)

Checked against the source and a disposable server of Rakazo 0.41.0. The calls are recorded in `rakazo-0.41.0.md`.

- C1 Version: Rakazo does not report its version number. Its loopback health answer names the source revision and every RPC answer names a build id, so the daemon maps the tested revision to 0.41.0 and names any other by its short revision or build id
- C2 Board and scope: the board draws Talk and Add, but voice is out of scope and nothing specifies attachments. The message box has only the text field and Send or Stop
- C3 Approvals: Rakazo's cards also offer "Always allow". That reaches beyond the action shown, so the card offers only approve and refuse, and the daemon refuses any other answer to an approval
- C4 Secrets: a request for a password, a code or a login, a tool's form and a computer hand-over count as unsupported content. They are named and opened in Rakazo, and still count as needing the owner
- C5 Ordering: bot messages arrive on the live stream without their position. The daemon treats the stream as a signal and takes messages and their order from the snapshot; only the text being written comes straight from the stream
- C6 Stopping: Rakazo keeps no trace of a stopped run in the conversation, so the daemon adds the "stopped" line itself and keeps it across restarts
- C7 Attention: apps up to build 71 would try to open an agent entry as a Pi session. The agent travels in its own `agent` field of the same attention message, which they ignore, and the app merges it into the one list
- C8 Unprompted: a message counts as unprompted when no message of the owner belongs to its run. It notifies even while another part of the app is on screen; an ordinary reply notifies only in the background, as for other chats
- C9 Interruption hours exist only as a sentence in the agent's instructions. The daemon reads a "between HH:MM and HH:MM" sentence about proactive messages there and otherwise reports them as unavailable
- C10 A long task is a run of two minutes or more
- C11 Settings live in their own owner-only files beside the daemon configuration (`agent.json`, `agent-session.json`, `agent-artwork/`), because the configuration is strict and an older release must still load it after a rollback
- C12 Sign-in: the setup command asks for the password without showing it, exchanges it for a session and keeps only the session. Rakazo sessions last seven days and are extended by use
- C13 The phone and daemon exchange a reduced form of each message made from an allow-list of fields, so a new Rakazo field cannot reach the phone unseen
- C14 This repository is public, so the agent's name, address and artwork appear only in the private files of C11

## Verification

- Mac keeps the agent connected: when the daemon, Rakazo or the network restarts, verify the connection returns and missed messages appear once and in order
- Sign-in stays on the Mac: when the phone loads the agent chat, verify no response or log line contains a Rakazo credential
- Expired sign-in: when Rakazo rejects the stored session, verify the agent chat says that sign-in is needed on the Mac and keeps the loaded history readable
- Untested version: when Rakazo reports a revision other than a supported one, verify the agent page shows that the version is untested and names it
- Agent in Sessions: when the phone is paired with a Mac that has an agent configured, verify its name, character and latest message appear at the top and open the agent chat
- One ongoing conversation: when the owner opens the agent chat and scrolls up, verify earlier messages load in order without moving the visible text
- Send and follow a reply: when the owner sends a message and the connection drops and returns, verify the message appears once in Rakazo and the complete reply is shown
- Stop work: when the owner taps Stop while the agent is working, verify Rakazo stops the run and the chat shows that it stopped
- Answer a question: when the owner taps a choice, verify Rakazo records that answer and the buttons can no longer be tapped
- Approve one exact action: when the owner approves an action that has expired, changed or been answered elsewhere, verify nothing runs and the card shows its current state
- Unsupported content: when a message contains an unsupported block, verify the rest of the message is shown and the block opens in Rakazo
- Minimal agent screen: when the owner opens the agent chat, verify only the agent controls from the approved board are visible
- Character shows status: when the agent messages first, works, needs approval, finishes a long task, fails or becomes unreachable, verify the matching pose is shown and the plate states work or connection problems in words
- Private artwork: when the artwork is missing or not downloaded, verify the chat works with the neutral icon and the published app contains no character artwork
- Open the agent page: when the owner taps the character and then goes back, verify the page opens and the conversation returns at the same place with its draft kept
- Page contents: when the agent page opens, verify each row shows its current value or says that it is unavailable
- Unfolded layout: when the owner unfolds or folds the phone, verify the layout changes without losing the draft or reading position
- Agent needs the owner: when the agent sends one while its chat is not on screen, verify one notification appears, Sessions marks the agent and tapping the notification opens its chat
- Agent chat read state: when the owner opens the agent chat, verify its notification and unread marks clear while pending approvals remain
