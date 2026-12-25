Board: `design/boards/who-works-on-what`. Sessions follow direction A, the project list direction B.

## Decisions

**D1. What holds a bead.** A chat holds a bead when its successful command claimed it (`bd update <id> --claim`, or a status of `in_progress`), no other chat claimed it later, and the board still has it in progress. Closing or editing a bead in passing never counts. A forked chat repeats its parent's history with the same times, so on a tie the chat created first holds it.

**D2. The spec of a chat.** The change its held bead belongs to, else the change it worked on last (bench-jump-and-gutter D1). Only the latest counts: when that change has no open tasks or is archived, nothing is shown, rather than an older one.

**D3. Where a change is read.** From the worktree named after it, else the project's main checkout, else any other prepared worktree. Its `tasks.md` is read from disk without the OpenSpec CLI.

**D4. `GET /api/v1/work`** returns, per conversation file, the change and the bead with its title, across all projects. Chat files are followed as they grow, as for `spec-chats`. A board is read only for a project whose chats worked on something, and is kept for 15 seconds.

**D5. Additions.** `plan` gains `claimed` (in progress, no epics, with the time it was claimed). `spec-chats` gains `claims`, the holding chat per bead, and `current` on each chat: whether the change is that chat's latest work. All are optional to the app, so either side may be older.

**D6. Unknown is said, not guessed.** A claimed bead without a chat reads "chat not known" and offers a new chat. A row without known work has no line and keeps its height. Under a project's folder a row without chips shows its work in their place.

**D7. All work.** On a bench with an active change, a row below it opens the project list in place of the cards, with a way back. It is not a new screen.

## Component inventory
- `SlimSessionRow`: gains one optional line; same type styles and icons (`Checklist`, `Schedule`).
- `IssueTag`'s look moves to `ui/components/PiIdTag` and is used by the bench and the row.
- `PiCard`, `CardHeader`, `JumpButton`, `JumpNote`, `BenchPulse`, `NextRow`, `PiDivider`: reused as they are.

## Limits
- A claim made through a shell variable is read from what `bd` prints. If that output was hidden or cut off, the chat is not known.
- A bead of another repository than the chat's own is not shown.
