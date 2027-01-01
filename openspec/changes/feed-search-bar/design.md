# Design

## Decisions

### D1. The shared frame does the fade
Feed already stands in `PiFloatingPage`. The bar goes into its `dock`, with the same `under` and margins as the box of Research, so its place and the fade behind it come from the same code and no value is new.

### D2. Searched on the phone
The phone has every open and saved item. The search looks at title, text, reason, interest and site; every word has to occur. Nothing is sent to the Mac.

### D3. Together with the filters
The chosen filter stays and counts. A change of the words begins at the top of the list, as a change of the filter does.

### D4. No Send
Results appear while typing. The magnifying glass stands where the paperclip does, and a cross to clear where Send does, only while there is text. Search on the keyboard closes it. Back clears the words first.

### D5. Not before the first day is settled
There is nothing to search then, and the page has its own button.

## Component inventory

| Element | Built from |
|---|---|
| Place, fade | `PiFloatingPage` `dock`, `piDockBox`, `spaceBelowPage`, `PiSpacing.composerPageMargin`, `composerBottomGap`, `CHAT_WIDEST` |
| Box | `PiComposerShell`, `piComposerCrown` |
| Text and hint | `PiComposerField` |
| Magnifying glass | `PiIcon` in the place of a round control, `PiSpacing.composerSendSize` |
| Clear | `PiIconSquareButton`, as in `CommandPicker` |
