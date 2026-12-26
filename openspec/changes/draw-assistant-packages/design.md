## Context

Drawn on the board `design/boards/assistant-in-app`. The larger board `assistant-primitives` shows the later pages.

## Decisions

### D1. The final text wins
`message_end` of an assistant message carries its content. If its text parts differ from the streamed ones, the rows take the final text in place, by content index. If they are the same, which is nearly always, nothing is published, so scrolling and streaming stay as they are. A message that failed or was stopped keeps what was streamed.

### D2. `Space` is its own card, not a `Canvas`
The host answers `space:client` with `Space`. The card holds a title, a summary and the id. Opening it calls `spaceLoad`, and `pi.space.save(ops)` calls `spaceSave`, both over the existing `a2ui.call`, so no turn starts and nothing is written to the chat. The page runs in the same locked-down WebView and sheet as a canvas: no network, no files, no navigation.

There is no question before a save, unlike a canvas. A canvas sends words to the model; a space changes only its own data on the owner's Mac, and the package checks each change.

### D3. A tap that was not saved says so
The page changes at once. Until the Mac answers, the sheet says "Saving"; afterwards "Saved" with the time. Without a connection the changes wait, in order, each with a name so that a repeated one counts once, and go out when the connection is back. The sheet and the card say how many wait. Closing asks nothing: the changes stay in the app and go out when the connection is back, as long as the app runs.

### D4. Sizes
`a2ui.call` carries 4 KB in and 256 KB out. The package lowers its limits to 160 KB for a page and 64 KB for data, so that a space always fits.

### D5. `HandOver` replaces the approval when nothing here can send
If no sender is connected and the client draws `HandOver`, `pi-outbox` returns this card and no `Confirm`: the owner reads the whole text and presses send in his own app, which is the approval. With a sender, `Confirm` stays.

### D6. The app builds the intent, not the model
The card carries fields (channel, people, subject, text, times, place), never an address to open. The app makes `smsto:` or `mailto:` with `ACTION_SENDTO`, or a calendar event with `ACTION_INSERT`. No permission is needed. Without an app for it, the card says so and offers to copy the text.

### D7. Only the owner knows whether it was sent
Opening marks the draft as handed over. When he comes back, the card asks, and "I sent it" is recorded as his word. Both go over `a2ui.call` (`outboxMark`), without a turn.

### D8. `Watch` says what it is for
The owner could not tell what the line of a look was for. A card of its own, `Watching`, has a picture, the present value, and its steps drawn over the checks, with those that are left. `Watch` stays as it is: the owner's agent is taught it, and it works by asking and answering, not by reading a routine. One card for each routine is updated in place; the message that starts a run is one quiet line with the time, and a run without a change is left out of the chat. A run without a number shows its last finding instead of a chart.

### D9. Pictures in cards and pages
A space's pictures come from the Mac one at a time over `a2ui.call` (`spacePicture`), are kept in the existing picture cache that `PiMemoryTrimmer` clears, and are the only requests the page's WebView is allowed. A `Space` card shows its cover and up to four more. The options of `choice` and `Choice` take a picture and a deciding fact; `Shortlist` narrows by a number and stays without. Their pictures and the one of a watch come from the web, by themselves only when a tool gave the address (D13 of `add-a2ui-chat-surfaces`). Every picture has a fixed size before it is loaded, so the chat does not move. A picture that fails leaves the row without one.

### D10. Text and invitation look like what they become
A text is shown as a bubble under the person's name, an invitation in the hours of its day with what is already there.

## Component inventory

| Element | Existing part |
|---|---|
| Cards | `GenBlockCard` |
| Sheet and page | `A2uiCanvasSheet`, its WebView and states, split so that both use them |
| Buttons | `PiPrimaryButton`, `PiTextAction` |
| Facts on the card | the rows of `A2Confirm` |
| Unsaved changes question | `PiDialog` |
| Watching | `PiCard`, new shared `PiFigure`, `PiPhotoTag`, `PiStepHistory` in `ui/components/PiFigures.kt` |
| Pictures | `A2uiRemoteImage` and its cache |
| Receipt | `A2uiReceiptRow` |

New shared parts, in `ui/components/PiFigures.kt`: a large number, a tag on a picture, an initial, a history in steps, the hours of a day.

## Risks

- **Replacing text at the end could move the chat.** Only when it differs, and the follow-the-end rule is tested with a card that is taller than the tag.
- **Calendar apps treat guests differently.** The card tells the owner to check the guests. Tested with Google Calendar and Samsung Calendar on the test phone.

### D11. Candidate pictures stay folded
A tool can say `details.imagesFor: "agent"`. Its images then show only in the unfolded step. Without it, finding pictures for five things put fifteen of them in the chat.

## Evidence (26 December 2026)

- **Real packages, throwaway daemon, A35** (`AssistantPackagesLiveTest` against `idea-lab.ts` with `LAB_PACKAGES`): a space arrives as a card in the live chat, a tick is stored on the Mac and is there when an old card is opened again; Messages and the calendar open filled in, and nothing was sent or saved; a quiet check leaves only the card up to date; a lower price is told with its card; choices show their pictures.
- **The page's limits, A35** (`PackageCardsLiveTest`): its own picture loads, a picture and a request to the web are refused, data that contains `</script>` is harmless, no change is sent twice.
- **A real model** (`claude-opus-5-6`, pi-spaces alone): it read the guidance, looked at candidates and made two pages, for a telescope evening and for houseplants, both opened on the A35. This found two mistakes no scripted test had: data sent as text, and pictures named without their ending.
- Wikipedia refused requests for a while during the tests. A name is now looked up without the search, and requests are spaced.
- `project names and pi-chat detection` fails in the daemon's tests on `main` as well; it reads the real code folder.
