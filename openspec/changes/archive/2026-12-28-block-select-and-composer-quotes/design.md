# Design

## Decisions

- **D1: Blocks first, always.** The dialog starts on Pick blocks for every message, also one with a single block, so that the tile always does the same. Pick blocks is now the first segment, Free select the second.
- **D2: The draft stays Markdown.** Quotes are drawn by a `VisualTransformation` with an offset mapping. Sending, history, extensions, the slash and mention lookups all keep reading the same text.
- **D3: What is a quote.** A line that starts with `> `, and a bare `>` directly next to such a line (an empty line inside a quote). A single typed `>` stays visible until a space follows, so typing never hides a character by surprise.
- **D4: Leaving a quote.** Backspace at the start of a quoted line removes its whole `> `, not only the space. Enter starts a plain line.
- **D5: The box scrolls outside the text field.** The bar has to cover wrapped lines, so it is drawn from the text layout. `BasicTextField` does not tell its inner scroll position, therefore the height limit and scrolling move to a `verticalScroll` around it. The limit of seven lines stays.
- **D6: Not in a bash draft.** With `!` in front, `>` is a redirect, and the draft is drawn as typed.
- **D7: Folded preview.** The one-line preview leaves the `> ` out.

## Component inventory

- `PiSeg`, `SelectableBlockCard`, `MessageQuickTile`: as they are.
- Quote look: `mdQuote`, `mdQuoteBorder` and the tint of `PiBlockQuote`. New shared part `ui/components/PiQuoteDraft.kt`, since nothing draws a quote inside an editable field.

## Risks

- A wrong offset mapping crashes the field. Unit tests check every offset both ways on mixed drafts.
- The cursor must stay in view in a long draft now that the outer box scrolls. Checked on the emulator.
- Markdown counts a plain line directly below a quote as part of it, so such a line is drawn in the quote once sent. Quoting from a message always adds an empty line, which avoids it.
