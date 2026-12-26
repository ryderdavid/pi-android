## Decisions

### D1 The phone handles `chat.archive` itself
`StudioChatHost.act` calls `archiveOpenChat()` for `chat.archive` and reports the action as handled, so nothing reaches the agent and no reply starts in a chat being closed. The surface gets no receipt, so after Undo the button works again. The assistant's own chat has another host and is unchanged. The prompt keeps "On chat.archive, call archive_chat" for app builds from before this change.

### D2 `archive_chat` still confirms
There the model decides that the owner asked. A misreading must not close the chat.

### D3 The countdown follows the recorded time
The bar ends when the archive takes effect: the record's `at` for a pending archive, else ten seconds from now. A drawer that opens late, or a daemon that still allows five seconds, shows the true time left. The daemon already accepts a delay up to 60 seconds.

### D4 One length for every archive Undo
The drawer's own archive actions use the same bar and time.

## Component inventory
- `WorkspaceSnackBar` / `PiNoticeBar` with its action: the existing Undo bar. The seconds go in the action label ("Undo · 8s"). No new drawing.
