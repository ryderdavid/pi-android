## Why
Several chats run on the Mac at once. The Sessions drawer only shows which are replying, so the owner has to open chats to find out which one asked something, failed or finished, and nothing tells them while the app is in the background.

## What Changes
- The Mac records, for each chat, whether it needs the owner: it **asked** something, it **failed**, or it has a **new reply** nobody has read. Opening or answering the chat clears it.
- The Sessions drawer lists those chats in a "Needs attention" section on top, marks their rows everywhere, and the chat's Sessions button shows how many there are.
- The phone notifies when a chat needs the owner or finishes while it is not on screen. Tapping opens that chat.
- Settings gets a Notifications section.

## Capabilities
### New Capabilities
- `chat-attention`: which chats need the owner, how the app shows it, and when it notifies.

## Impact
Daemon: new `attention.ts`, `session.ts`, `server.ts`, `library-state.ts` (shared file lock). App: new `studio/attention/`, `SessionsScreen.kt`, `SessionSlimRow.kt`, `ChatTopBar.kt`, `PiRoot.kt`, `MainActivity.kt`, `PiApplication.kt`, `ChatMessagesScreen.kt`. Needs a daemon release; with an older daemon the app works as before.
