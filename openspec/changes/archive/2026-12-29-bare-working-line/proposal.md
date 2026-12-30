# Working, finished and thought lines without a bar

## Why
The working indicator draws a tinted, outlined bar across the whole chat, and so do the finished steps and the thought line. The owner wants them as text on the page, with the chevron next to the words (board `design/boards/bare-working-line`, screens 4b and 5). He also saw that the pulsing dot is not centred in its circle.

## What Changes
- Folded, the working, finished and thought lines have no background, outline or full width.
- The chevron follows the words, or the time once finished. A long command is cut before its step number.
- The dot and the circle of a beacon are drawn around one centre, and the dot is 8 dp.
- Opened, the steps and the thinking keep their card.

## Impact
- `ActivityGroupBlock.kt`, `ThinkingBlockBlock.kt`, new `ui/components/PiBeacon.kt`.
- The agent's computer strip uses the same beacon and gets the centred one.
