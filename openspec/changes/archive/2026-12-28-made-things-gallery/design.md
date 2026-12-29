## Decisions

### D1. The Mac keeps the list
`made.ts` reads what is there and writes nothing into it: `spaces/*/space.json`, and the assistant's chat files, also those of cleared conversations. A chat file only grows, so each is read on from where the last look ended. Nothing asks his process, and no model runs.

### D2. What counts
Something the owner may want to look at again. Spaces; the reports of the specialists, one for each piece of work, the newest; and cards that show something: comparisons, charts, plans, places, trips, watches, and elements the assistant defined. Cards that only ask (a choice, a yes, an approval, the mail) are not things and stay out. The same card shown again is one thing: by its element, its routine, or its type and title.

The board has Pictures as well. On 28 December 2026 the only pictures in his conversations are screenshots of his own computer, so there is nothing to list. A filter is drawn only for a type that exists.

### D3. Names
At most three words, made by rule from the title: the part before a colon or a comma, without a leading article and without a small word at the end. The owner can rename. His names, pins and archived marks are kept in `assistant/made.json` and touch nothing else: archiving a space here only takes it out of the gallery.

### D4. Routes
`GET agent/made` (with `q` for a search in names and contents), `GET agent/made/text?key=` for a card or a report, `POST agent/made` to pin, rename or archive. They pass through the relay like his other calls. The view says `made` when they exist.

### D5. Previews are pictures the phone takes
A page, a card or a report is drawn once on a hidden stage as wide as a small phone, photographed, and kept in the app's cache under its key, its revision and light or dark. One at a time, and only for what is on screen. A space's page runs in the same locked-down view as before; what it tries to save while it is photographed is dropped. A card or a report is laid out narrower than a phone, so that its words can be told apart in a tile. Until its picture is there a tile shows the icon of its type.

### D6. Opening
A space opens on its full screen. A card or a report opens on a screen of its own, to be read: an old question must not be answered by accident. Its link to the Mac only loads (`onlyLoads`), whatever a card asks for. "Show in the chat" goes to where it came up, loading older messages when needed; it is offered only for the present conversation.

### D8. Time is counted back
Past 7 days and past 30 days instead of the board's week and month: on a Monday, "this week" would leave out yesterday.

### D7. Place
Folded, the gallery covers the chat like a side conversation. Unfolded it takes the right pane. A side conversation and the gallery take each other's place. The chat, its draft and its place stay.

## Component inventory

| Element | Existing part |
|---|---|
| The button, Back, Search, Sort | `RoundButton` |
| Filters | `PiChip` |
| Menus | `PiPopover`, `PiMenu` |
| Search | `PiSearchField` |
| Held thing | `Dialog` with `ConfigurePiDialogWindow`, `piSurface` |
| Rename | `PiDialog`, `PiTextField` |
| Undo | `PiNoticeBar` |
| Preview | none fits: new `MadePreview`, clipped to a corner from `PiShapes` |
| Reading a card or report | `AgentText`'s parts, `RoundButton` |

## Risks

- A page that changes after the picture was taken (a clock) looks older than it is. The picture is taken again when its revision changes.

## Evidence (28 December 2026)

- Read once over the owner's real folder, without changing it: twelve things, 17 ms for the first look and 1 ms after that. Every name had three words or fewer.
- `made.test.ts` (6 tests), `MadeRulesTest` (6 tests).
- Emulator with Android 16, the real packages and made-up things (`LAB_MADE`), `AgentCardsLiveTest`: a picture of each type, a page that saves at its start left unchanged, filters, sorting, search inside a report, opening each type and back, archive with undo, taken back, renamed, the way to an older message, unfolded beside the chat. Looked at in dark, light and at a text size of 1.5.
- A real watch shows its present state and none of its buttons; an element is found by its contents and opens.
- A picture from the web in a card of a cleared conversation has to be tapped to load: where its address came from is no longer known (D13 of `add-a2ui-chat-surfaces`).
- Not done: a real phone, and the week agenda of `pi-elements` itself (a stand-in with the same kind of surface was used).
