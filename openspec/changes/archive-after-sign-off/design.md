## Decisions

### D1 The package says it, the host decides
Archiving belongs to the host, so `pi-sign-off` only emits `signoff:finished {chat, title, reply}` after `finish` passed its checks. A host that will close the chat answers `reply({closes: true})`, and the tool then tells the agent so. Nobody answers in the terminal or in the assistant's own chat, which never registers the archiver.

### D2 The owner's "it works" is the approval
The tool has checked the result itself, so unlike `archive_chat` (archive-button-countdown D2) this does not rest on the model's reading of a request. Undo covers the rest.

### D3 After the last task means after `agent_settled`
`finish` is not always the last call: a note or a board push can follow. The archive is written only when no retry, compaction or queued message will run any more.

### D4 What keeps the chat open
- `finish` has `left`: other work in this chat that is not done. Then nothing is emitted.
- The last reply asks something (`judgeReply`, as for "Needs attention"), offers `progress.proceed`, failed, or was stopped.
- The owner wrote after `finish`. Messages of extensions don't count.
- A package objects: the host emits `chat:closing {chat, keep(why)}`. `pi-routines` objects while a routine of this chat is active, because it runs only while the chat is open. Asked at `finish`, so that the reply is right, and again at the end.

### D5 A turn that starts during the countdown takes it back
A goal or the owner can start one within the ten seconds. Then the pending archive is removed. A later turn leaves it alone.

## Component inventory
Nothing new on screen. The phone leaves the chat and shows Undo as it does for `archive_chat`.
