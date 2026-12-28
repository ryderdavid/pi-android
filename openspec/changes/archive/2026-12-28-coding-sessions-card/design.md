# Design

## Component inventory

- `PiCard` as the frame, `PiDivider` between rows, `PiIcon` for marks
- `PiPrimaryButton` to the place, `PiTextAction` for the fold-outs, `piClickable` on names and on the folded line
- `PiType`, `PiSpacing` and palette tokens. No new drawing

## Causes of the false ends

- After rollouts several daemons live side by side and swept one record. Each took sessions of a newer daemon for dead. A daemon without the assistant also set the "untold" mark again after failing to tell, and the one with him told it again. `24df519a` mends new daemons, while old ones keep writing the old file.
- A chat opened again has a new session ID, but the record kept the first. After a minute its work looked dead.
- Any chat in the same worktree counted as the session.

## Decisions

### D1. New file
Records live in `coding-work.json`. The holder adopts newer entries that older daemons write to `coding-sessions.json`, except their "cut off", which they cannot judge, and clears their "untold" marks. Working sessions are refreshed in the old file as well.

### D2. Identity
Session ID or conversation file, never the worktree alone. Beginning a turn updates the ID in the record.

### D3. Stopped
Turns that failed and processes that are gone everywhere become `stopped`. That is a status, not news. Ten minutes later it asks for attention, unless the person stopped it.

### D4. Two texts
`report_back` gets an optional `owner` object: name, text, needs (approval, try, drawings, answer), try, board, untested, left. Texts of more than two sentences, or in the third person, are refused, and the session writes them again. Lacking the object, a row has a name and a status. A pending question brings its own step.

### D5. The card
An extra line of the screen, as approvals are, not an entry of the conversation. `coding-card.json` holds its place and which waits were announced, each named by session and start. Place and marks are saved in one write, so restarts change nothing.
On the wire it is a text block with a `sessions` field: older apps draw the text, a line per session.
Finished ones leave after a day. Archived chats and removed worktrees do not appear.

### D6. The report
A custom message as before, marked as information. `details.card` means that nobody draws it. Entries without the mark look as they did.

### D7. One notification
It comes from the assistant's entry. The chat's own entry gets `quiet`, which the app honours. Is the chat open on a phone, its own entry speaks instead.

### D8. Places
A session ID and a kind. `GET /api/v1/agent/place` says where that is, or that it is gone. The app then opens the chat and in it the board or checklist. Nothing is sent to the session.
In cards a Button calls `openUrl` with `https://studio.invalid/session/<id>/<kind>`: the card library lets only web addresses through, and that name is reserved, so it leads nowhere outside the app. Other addresses are confirmed first, as before.

### D9. Back
The app remembers the line and offset it left, while that chat is still in front. A board opened from the card closes to the assistant.
