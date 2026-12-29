## Decisions

- **D1 The same answer.** The Mac sends the `a2ui.action` that the card in the chat sends (`signoff.submit` with works, problems, waiting). The chat shows its receipt and pi-sign-off handles it as always. Nothing else keeps a state of its own.
- **D2 `POST /api/v1/changes/:id/answer`** `{file, surface, works, problems, summary}`. The chat is read again first. It is refused with 409 unless that checklist is open, is the latest one, and every item still waits. Items of other changes in the same checklist go along as waiting.
- **D3 Into the chat** as builds do it: its live session, or one opened for it. A session that an earlier daemon still has is reached through that daemon's `tell`, which learns `action`; an older one knows only messages and gets the answer in words (found by the owner in build 126: a chat that works all day stays with its old daemon).
- **D4 Sent.** A receipt in the chat after the latest checklist entry means answered. Until it is written, for a chat that is busy, the Mac remembers it for 30 minutes. Answered items leave "Needs you" and are shown as sent.
- **D5 No single tap sends.** Marks are kept on the phone as for the card, in the same place, so both show the same. An open card now follows them.
- **D6 The jump** looks for the checklist by its surface ID, loads earlier pages until it is there, and says so when the chat has no such checklist.
- **D6a Plain text.** A checklist that was listed as text has no card. Its answer goes to the chat as a message in words.
- **D6b Unfolded by a button.** "Sign off" unfolds the list in the change; what was begun stays unfolded. Records that are incomplete no longer block answering, because the Mac reads the checklist again before it sends.
- **D7 Older Macs:** 404 on the route, and the owner is told that the Mac needs an update; Open in chat still works.

## Component inventory

The rows and the button of `A2SignOffCard`, moved into a shared `SignOffList` that both use; `PiVerdictToggle`, `PiTextField`, `PiPrimaryButton`, `PiTextAction`. Nothing new is drawn.
