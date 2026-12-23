## Context

`StudioChatHost` already splits the unfolded screen into the chat and `StudioCanvasPane`, but only with Idea mode on and only for briefs, sources and expanded blocks. `A2uiSessionStore` holds every surface of a session and knows which ones later answers update (`liveAt`). The transcript carries every tool call with its arguments, status and diffs. The daemon lists OpenSpec changes for the continue sheet and has no Beads reader.

## Decisions

**D1. Facts come from the app and the Mac; Pi draws only special cards.** Running command, changed files and pages read are projected from the transcript. Spec and issue progress is read from the repository. No prompt text asks the model to keep a bench up to date, so facts cost no tokens and cannot go stale in a different way from the work.

**D2. One pure function decides.** `LiveBench.project(...)` takes the transcript, surface view, plan and owner choices and returns the cards. Everything about what shows is unit-tested there; Compose only draws.

**D3. Cards hold still while Pi works.** When a turn starts or ends, the wanted cards are taken as they are. During a turn, cards already shown keep their place and update; new ones join at the end, and only between steps, never while text is arriving. The first draft allowed no change at all during a turn, but a long first turn would then have had no bench for its whole length. New cards wait for a first read of the plan that is under way, so the change card is not added under cards it belongs above. Exceptions: an owner action (pin) and a surface that was deleted.

**D4. When it is worth showing.** Any one of: an active change, a What's next list, a live or unanswered surface, a changed file, or three pages read. A running command alone is not enough, or the bench would open for every short answer.

**D5. Which surfaces move.** An unanswered interactive surface from the latest answer, a surface a later answer has updated, and anything pinned; newest first, at most three. A display-only surface stays in the conversation. A surface is drawn in exactly one place: its fence shows a one-line link while it is on the bench.

**D6. Active change, never guessed.** In order: the change a worktree session was made for; the last change whose files this session wrote or whose issue it claimed; the only change it read. Two or more read and none written means no active change, and the list shows instead.

**D7. Reading the plan.** `GET /api/v1/workspaces/:id/plan`. Changes come from the pinned OpenSpec CLI (`list --json`), sections and tasks from `tasks.md`, issues from `bd --readonly list --all --json` and `bd --readonly ready --json`, which run safely beside an agent's own `bd`. A section is linked to an issue by an id written in its heading, else by `<change> §N` in the issue title. Anything else is counted, not guessed. Either tool missing or failing hides its part and never fails the other. Results are capped, and text is clipped.

**D8. When to refresh.** On attach, when a turn ends, and a moment after a settled tool call that touches `openspec/` or runs `bd` or `openspec`. No polling and no file watcher.

**D9. Disagreement.** Shown when a change has unticked tasks but every linked issue is closed, or every task is ticked but a linked issue is open. The button sends a normal message that asks Pi to check; nothing is changed from the phone.

**D10. The bar.** Same cards, summarised to at most three segments. It shows when the bench is collapsed or the screen is narrow. With an unanswered question it draws that surface, and Later puts it away until the next question. Collapsed is one app setting; pins belong to the session. On a narrow screen questions stay in the conversation, where they already fit.

**D11. Briefs, sources and expanded blocks keep the pane.** They open over the bench and it returns when they close. Idea mode no longer decides whether a wide pane exists; it still decides what Pi draws.

**D12. Test counts.** Gradle's XML reports are written only when a run ends (checked on 9.6: 305 test events arrived during the run, the XML after it), so an init script adds a listener to each `Test` task and appends one line per finished test to the file named in `PI_LIVE_TESTS`. The daemon sets that variable per session and serves counts from `GET /api/v1/sessions/:id/tests`. The total is the previous completed run of the same task. The app asks once a second only while a Gradle command is running. Without the script the card shows the command and its time, as before.

**D13. Shortlist.** `items[] {id, label, detail, amount}`, `limit` (@path), `min`, `max`, `step`, `unit`, `value` (@path, id). Items over the limit are dimmed and say by how much; they stay selectable. Action `shortlist.submit {id, limit}`.

## Risks

- A reflow when the bench opens. D3 limits it to the edges of an answer; the pane slides in and the chat changes width once.
- An `openspec` or `bd` change of output. Parsing is tolerant and each part fails alone.
- Issue links depend on naming. Unlinked issues are shown as a count so nothing is silently dropped.
