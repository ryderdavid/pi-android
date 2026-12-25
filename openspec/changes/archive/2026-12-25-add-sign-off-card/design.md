## Context

Design: direction B of `design/boards/release-sign-off`, chosen by the owner on 25 December 2026.

## Decisions

### D1. The card
`SignOff` takes `title`, `items[] {id, label, try}` and one action, `signoff.submit`, with `{works[], problems[{id, note}], waiting[]}`. The button counts for the owner: "Close 3, fix 1", "Close 2, leave 2", "Everything works, close it out". It is off until one item is answered. A ✕ without a note can be sent; the agent then asks. A second tap on a mark takes it away.

Answers and notes are kept while the owner leaves the chat to try something, which is the normal use. The other cards' saved state does not outlive leaving the chat, so this card writes its marks to the phone's preferences by surface ID, for the last twelve cards.

No chat is taught the card. The package writes it, so the instructions of Idea mode don't grow.

### D2. After sending
The card becomes the usual one-line receipt ("3 work, 1 problem"). The items that are left come back in a new card from the package, so an old card can never be sent twice.

### D3. Holding attention
A package emits `attention:hold {id, count, text}` on Pi's event bus. The SDK host checks and shortens it, and sends `attention.hold` as an event. The daemon stores it with the chat's record as `hold {count, text}`. While it is there, opening the chat, "Mark all read" and a new turn do not remove the record. `attention:release`, archiving the chat or deleting it does.

The stored `kind` stays `answer`. An older daemon that reads the same file rejects the whole file on an unknown kind, and would then forget every chat. An unknown field is only dropped.

### D4. One notification
The phone notifies when the turn that opened the hold ends, and not again when the count changes. A hold that starts during a turn is recorded at its end, together with the card. A question or a failure in the same chat is shown first, and the hold returns after it.

### D5. The sessions list
The status chip says "4 to check" instead of "Needs you" when a count is known. Place, colour and order are the same.

### D6. Telling packages about the card
The host answers `signoff:client` on the bus with the cards it knows. The phone's own Linux sessions use the same host and get the same answer.

## Component inventory

| Part | From |
|---|---|
| Card, header, count | `GenBlockCard` with `Lucide.ClipboardCheck`, as `PlanReview` |
| Item row | the `PlanReview` row: `PiShapes.cardInner` on `pageBg` |
| ✓ and ✕ | new `PiVerdictToggle` in `ui/components`: 48 dp target, 34 dp circle, `PiIcons.Check` and `PiIcons.Close` |
| Note | the field `A2uiBasic` uses for `TextField` |
| Button | `PiPrimaryButton`, full width |
| Receipt | `A2uiReceiptRow` |
| Status chip | the chip in `SessionsAttentionUi` |
