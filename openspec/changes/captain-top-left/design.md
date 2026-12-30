**Spec of the look.** Board `captain-top-left`, revision 3, direction `c`, signed off by the owner on 30 December 2026 ("C, with the chevron", with the turning ring while he works). It extends `team-stack` revision 8. The board does not show the ring; it was described to the owner before he chose.

## Component inventory
| Part | From |
|---|---|
| The figure and its circle | `Figure` (44 dp circle, as the Team button) |
| The chevron | `PiIcon(PiIcons.ChevronLeft, PiIconSize.Tile)` |
| The ring | `PiSpinner(around = true)`, as around the Team icon |
| Press, haptic, scale | `piClickable` |

## Decisions
**D1. One figure on the way.** The one in the middle and the one at the top left are two composables of different size. While he moves, the first is invisible and the second is drawn, beginning at the place and size of the first. Only layers change per frame: no layout.

**D2. His own state.** While somebody else has the word, `AgentView.mood` is that one's (`room-talk.ts`). The ring follows `AgentSummary.mood`, which is always the assistant's own. So a Mac of any age works.

**D3. He stays in the list of the Team icon.** The owner was told so with the board.

**D4. A Mac without a shared conversation** never gives anybody else the word, so he never leaves the middle. If he cannot be reached, he is in the middle with the warning, as before.
