# Proposal

## Why

The owner copies or quotes one part of a reply far more often than a free range of text. Long-pressing a message offers "Select & copy", which opens on Free select; the blocks he wants are behind a second tab. What he quotes then shows in the message box as plain `> ` text, although the chat draws quotes as quotes.

## What Changes

- The middle tile of a message's long-press sheet is named "Pick blocks" and opens the message split into blocks. Free select stays one tap away.
- Quoted lines in the message box look like quotes: no `> `, the quote colour, and the bar and tint used for quotes in replies. The text that is sent, copied or kept as a draft is unchanged.

## Capabilities

### New Capabilities

- `message-block-select`: Which way of selecting a message's long-press sheet opens.
- `composer-quotes`: How quoted lines look and are edited in the message box.

### Modified Capabilities

None.

## Impact

`ui/chat/MessageActions.kt`, `ui/chat/MessageTextSelect.kt`, `ui/screens/ChatComposer.kt`, a new shared part in `ui/components`. App only: no daemon, protocol or settings change.
