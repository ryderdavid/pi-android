## Why

Archived and pinned chats are recorded only in the phone app (`ArchivedSessionsStore`, `PinnedSessionsStore`). Reinstalling the app or using another device loses them, and nothing on the Mac can see or change them. An agent asked to archive the current chat cannot do it, and the drawer refuses to archive the open chat.

## What Changes

- The Mac keeps the record for Mac Studio chats: archived chats, archived projects, pins and the auto-archive policy, in one file in the agent directory. Chat files are not moved or edited.
- The daemon serves that record and accepts small, repeatable changes to it.
- The phone shows the Mac's record, keeps a cached copy for offline display, and queues changes made offline.
- Existing phone archives, pins and policy are copied to the Mac once.
- A new `archive_chat` tool archives the current chat after an approval card. When the reply ends, the phone leaves the chat and offers Undo for five seconds.
- The chat's own menu gets Archive with the same leave and Undo.

## Capabilities

### Modified Capabilities
- `studio-session-library`: Mac-owned archive, pin and policy record; archiving the open chat.

## Impact

- Daemon: new `library-state.ts`, routes in `server.ts`, tool in `idea-extension.mjs`.
- App: `StudioApi`, `ArchivedSessionsStore`, `PinnedSessionsStore`, `SessionsScreen`, `ChatTopBar`, `ChatScreen`, session operations.
- Supersedes the phone-only storage decision (D1) in `sessions-archive-and-chat-pin`.
- Chats run by the phone's own engine keep their record on the phone, where the chats themselves live.
