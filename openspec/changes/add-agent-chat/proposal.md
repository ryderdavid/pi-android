# The owner's Rakazo agent in Pi Studio

## Why

The assistant runs in Rakazo on the Mac, but the owner works in Pi Studio. Without a connection here he must open a second app to read, answer or approve, and he misses messages the assistant sends first.

## What Changes

Add the owner's Rakazo assistant to Pi Studio as one ongoing chat at the top of Sessions, with its own minimal screen, live replies, unprompted messages, approvals and an animated character whose page opens when tapped. The Mac daemon holds the Rakazo sign-in and relays everything to the phone.

- Mac keeps the agent connected: keep one signed-in Rakazo connection on the Mac and restore it without the owner
- Sign-in stays on the Mac: store the Rakazo session in an owner-only file and never send it to the phone or write it to logs
- Expired sign-in: report that Rakazo needs a new sign-in without retrying in a loop
- Untested version: identify the Rakazo version and flag one that this build was not tested with
- Agent in Sessions: show a configured agent above all other entries in Sessions and leave Sessions unchanged when none is configured or the daemon is older
- One ongoing conversation: show the agent's Rakazo conversation with older messages loaded on demand
- Send and follow a reply: deliver each message exactly once, show the reply as it arrives and mark a message as not sent while the Mac is unreachable
- Stop work: let the owner stop the agent's current work
- Answer a question: show the agent's choices as buttons and send the chosen answer
- Approve one exact action: show what an action will do and apply the owner's approval or refusal only to that action, without offering the standing "always allow" answers Rakazo has
- Unsupported content: show a readable label and a link to Rakazo for content the app cannot draw
- Minimal agent screen: show the character, name plate, conversation and message box without the model picker, context meter or tool controls
- Character shows status: match the character's pose and name plate to the agent's state and use one still pose per state when Android animations are off
- Private artwork: load the character artwork from the Mac and use a neutral icon until it is available
- Open the agent page: replace the conversation with the agent's page when the character is tapped
- Page contents: show pending approvals first, then next check-in, open work, notes, files, computer, approval mode and interruption hours, with those hours described as guidance the app does not enforce
- Unfolded layout: show the agent page beside the conversation on the unfolded screen
- Agent needs the owner: add unprompted messages, questions, approvals and failures from the agent to the existing attention list and notifications
- Agent chat read state: clear the agent's unread state in Pi Studio and Rakazo when its chat is read

## Capabilities

### New Capabilities

- `agent-link`: Mac keeps the agent connected; Sign-in stays on the Mac; Expired sign-in; Untested version
- `agent-chat`: Agent in Sessions; One ongoing conversation; Send and follow a reply; Stop work; Answer a question; Approve one exact action; Unsupported content; Minimal agent screen; Character shows status; Private artwork
- `agent-page`: Open the agent page; Page contents; Unfolded layout

### Modified Capabilities

- `chat-attention`: Agent needs the owner; Agent chat read state

## Out of Scope

- Rakazo blue-green updates, which will reuse the tests from this change
- Fastmail and calendar connections for the assistant
- Enforced quiet hours, because no Rakazo setting for them was found
- Voice messages and calls, including the Talk button drawn on the board
- Attachments, including the Add button drawn on the board: no requirement describes them
- Passwords, codes and other secrets the agent asks for, which are entered in Rakazo
- More than one agent
- Editing models, skills, routines or app connections from Pi Studio
- Installing on the owner's Fold, which needs his request

## Impact

pi-remote-daemon gains a Rakazo module, routes and a live stream. The app gains an agent chat screen, an agent page and a pinned Sessions entry, and extends chat attention and notifications. Normal chats and the phone engine do not change.
