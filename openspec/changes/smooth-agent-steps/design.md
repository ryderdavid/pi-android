## Component inventory
| Part | From |
|---|---|
| The plate | `NamePlate` with `piFloatingCapsule`, unchanged |
| Change of the words | `AnimatedContent` with the durations and easings of `PiMotion` |

## Decisions
**D1. The new words come up from below while the old ones leave upwards.** Half a line of travel. The old ones fade first and the new ones wait for that, because two lines on top of each other look like a smear (seen in the first pictures). The plate's own shape clips them, and its width moves in the same time.

**D2. The text is the key.** A step that is reported again does not move. If only the tone changes, only the colour fades.

**D3. Everything the plate says goes the same way**: his name, a step, Stopping, and trouble.

**D4. The outline stays on the page with his computer.** There "You have control" stands without a moving figure, and the outline is the sign for it. The owner spoke of the working state only.

**D5. Accessibility.** The words that leave are not in the semantics, so the live region reads each step once. With Android's animations off, Compose changes the words at once.
