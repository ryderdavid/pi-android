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
A page, a card or a report is drawn once on a hidden stage as wide as a small phone, photographed, and kept in the app's cache under its key, its revision and light or dark. One at a time, and only for what is on screen. A space's page runs in the same locked-down view as before; what it tries to save while it is photographed is dropped. Until its picture is there a tile shows the icon of its type.

### D6. Opening
A space opens on its full screen. A card or a report opens on a screen of its own, to be read: an old question must not be answered by accident. "Show in the chat" goes to where it came up, loading older messages when needed; it is offered only for the present conversation.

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
