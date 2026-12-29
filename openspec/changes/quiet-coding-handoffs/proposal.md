## Why

The owner finds a coding session far too loud in his assistant's chat: a wide button, a long approval and old reports. For him it is a delegation like any other. And the assistant and a session could not talk: the session had no way to ask, and each side waited for him to carry words across.

## What Changes

- In the assistant's chat a coding session is one line, drawn like the line of a specialist. Old reports are gone from sight.
- One short question per project. After "always" later handoffs just happen, unless the task holds text from mail or web pages.
- The session can ask and tell the assistant with `message_assistant`. He answers with `coding_session reply`. None of this shows in his chat.
- The coding chat shows what they said, folded, and a line that says they are connected, with Pause.

Drawings, agreed by the owner on 29 December 2026: `design/boards/assistant-talks-to-sessions` in `pi-studio-extensions`, revision 5.

## Capabilities

### New Capabilities

- (none)

### Modified Capabilities

- `assistant-coding-sessions`: talking without the owner, and what each chat shows of it.

## Impact

- `pi-remote-daemon`: records, delivery, reading his chat, one route, the tool for the session
- App: `AgentMessages`, `CrewParts`, the coding chat
- An older app shows the plain messages and no line. An older daemon sends no `link`, so the app shows no line.
