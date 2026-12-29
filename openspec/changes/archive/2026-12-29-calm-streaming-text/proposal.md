# Proposal

## Why

Replies land in uneven chunks, as they arrive, so the text jumps ("staccato and jaggy", the owner, 2026-12-29). Replies over 800 characters are also redrawn only about 20 times a second. He compared the styles on the board `design/boards/smooth-streaming` and chose soft letters with the Calm pace.

## What Changes

- A reply being written flows out letter by letter, each letter fading in, from a small buffer.
- Its pace is calm: about 200 letters a second at most, and it speeds up gently when it falls behind, never more than about a second.
- Long replies are redrawn more often, and the work per redraw is bounded by what it costs.
- The chat glides up by a new line instead of jumping.

## Capabilities

### New Capabilities

- `streaming-text`: how a reply appears while it is written.

### Modified Capabilities

None.

## Impact

`AssistantTextBlock`, `PiMarkdownText`, `PiInlineMarkdownText`, the chat's list, and the rule against throttling in `AGENTS.md`. The scroll logic (`TailFollow`) does not change.
