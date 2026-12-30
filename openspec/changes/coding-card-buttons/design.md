## Component inventory
| Element | Built from |
|---|---|
| Way to the place | `PiPrimaryButton(compact = true)`, as in Feed and the builds card |
| What to try, Details | `PiTextAction` at its own height |
| Open session, in the details | `PiSecondaryButton(compact = true)` |
| Frame and dividers | `slimGroupSegment` with `slimGroupColors`, as the builds card and the session lists |

## Decisions
- D1. No visible height is set on the card. Compose extends the touch area of a small button to 48 dp; lines of wrapped buttons are far enough apart for that.
- D2. The shared buttons have a fixed height. With large text the card gives them room for their line of text, which changes nothing at normal size. The shared parts stay as they are.
- D3. The test measures the touch area and not the drawn size, and taps just outside the drawn button.
- D4. The owner also wanted the flat frame of the builds card (2026-12-29). The card is built from the same segments as the lists around it, one for each row, and no longer from `PiCard`. What is in the rows stays.
- D5. The glow of the main button reaches 18 dp below it and was cut at the divider, 10 dp away. The owner chose no glow on the coding sessions card, Builds (its card and the button in Changes) and Feed (2026-12-30). `PiPrimaryButton(glow = false)` has the surface of the round send button (`piAccentSurface`), which has none either (openspec `composer-without-glow`). Large buttons in sheets and forms keep it.
