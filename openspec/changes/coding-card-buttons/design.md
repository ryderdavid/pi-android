## Component inventory
| Element | Built from |
|---|---|
| Way to the place | `PiPrimaryButton(compact = true)`, as in Feed and the builds card |
| What to try, Details | `PiTextAction` at its own height |
| Open session, in the details | `PiSecondaryButton(compact = true)` |

## Decisions
- D1. No visible height is set on the card. Compose extends the touch area of a small button to 48 dp; lines of wrapped buttons are far enough apart for that.
- D2. The shared buttons have a fixed height. With large text the card gives them room for their line of text, which changes nothing at normal size. The shared parts stay as they are.
- D3. The test measures the touch area and not the drawn size, and taps just outside the drawn button.
