# Design

## Component inventory

- `AssistantTextBlock`, `PiMarkdownText`, `PiInlineMarkdownText`: the reply is still drawn by them. No new visible part.
- The caret keeps the size and colour of the existing streaming caret.

## Decisions

- **D1: The pace is a plain class.** `CalmPace` takes how much has arrived and the time, and returns how far the text is shown. It has no Android in it. Values from the board: top speed 200 letters a second, given up gradually between 0.45 and 1 s behind, 220 ms fade.
- **D2: Laid out in words, revealed in letters.** The Markdown gets whole words slightly ahead of the visible edge, so no word jumps to the next line. The letters are revealed while drawing, so a frame costs neither parsing nor layout.
- **D3: No throttle.** The old 140 ms window broke following because growth came in bursts between publications. Here growth is steady, and following has since been driven by the measured layout. `TailFollow` stays as it is.
- **D4: The glide is only drawn.** When following moves the list by a line, the list is drawn that much lower and eases to its place. The scroll position is always the true one, so the follow logic sees nothing new. It moves like a spring without a bounce and is never further away than the top bar is high. No glide for the keyboard, a new row, a drag or a large jump.
- **D5: Redraw rate follows cost.** Long replies are parsed again after 33 ms or four times what the last parse took, whichever is longer, plus 1 ms for every 400 letters. The reveal does not depend on it.
- **D6: What is not paced.** Finished messages, a chat opened in the middle of a reply (what was there is shown at once), rewritten text, more than 2,500 letters at once (the chat caught up), cards and diagrams (their source is not readable text), and phones with animations turned off. Code and tables follow the pace but do not fade.
- **D7: The assistant's chat and the side chat too.** There the finished message is another row than the one being written. `FlowHandOver` lets it go on with the same flow. Their lists hang from the bottom, so the growing row itself rises (`risingRow`) instead of the list.
