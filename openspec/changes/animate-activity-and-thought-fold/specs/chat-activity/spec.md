## MODIFIED Requirements

### Requirement: Activity and thought blocks animate between folded and unfolded states
Both `ActivityGroupBlock` and `ThinkingBlockBlock` (including nested `ThinkingSpineItem`) SHALL animate smoothly when unfolding from their bare folded line into an expanded card and when folding back, using the app's `PiMotion` tokens (`PiMotion.standard()`, `PiMotion.tweenQuick()`, `PiMotion.durationQuick`/`PiMotion.decelerate`, `PiMotion.durationFast`/`PiMotion.accelerate`).

#### Scenario: Unfolding an activity group or thought block
- **WHEN** the user taps a folded `ActivityGroupBlock` or `ThinkingBlockBlock`
- **THEN** the expanded body unfolds vertically with `PiMotion.standard()` and fades in with `PiMotion.decelerate`
- **AND** the card background and border fade in smoothly from the bare page using `PiMotion.tweenQuick()`

#### Scenario: Folding an activity group or thought block back
- **WHEN** the user taps an expanded `ActivityGroupBlock` or `ThinkingBlockBlock`
- **THEN** the expanded body folds vertically with `PiMotion.standard()` and fades out with `PiMotion.accelerate`
- **AND** the card background and border fade back out to the bare folded line with no residual card chrome once settled
