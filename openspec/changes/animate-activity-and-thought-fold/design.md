# Design

## Component inventory
- `PiMotion` (`app/src/main/kotlin/app/pi/ui/theme/PiMotion.kt`): existing motion vocabulary — `PiMotion.standard()` spring for card expansion/collapse, `PiMotion.durationQuick` + `PiMotion.decelerate` for entering fade, `PiMotion.durationFast` + `PiMotion.accelerate` for leaving fade, and `PiMotion.tweenQuick()` for surface/border and pill cross-fades.
- `ActivityGroupBlock` (`app/src/main/kotlin/app/pi/ui/chat/activity/ActivityGroupBlock.kt`): activity group header, collapsed second row (`RunningStepTrail` / `ActivityBreakdownStrip`), expanded timeline spine, and collapsed `CompactActivityImageStrip`.
- `ThinkingBlockBlock` (`app/src/main/kotlin/app/pi/ui/blocks/ThinkingBlockBlock.kt`): standalone thought block and nested `ThinkingSpineItem`.
- `piSurface`, `PiDepth.Flat`, `PiShapes.card`: existing card surface modifier, modulated via `surfaceAlpha` and `borderColor` alpha during the transition.
- `Modifier.toggleContent`, `TranscriptRowAnchor`, `TailFollow.holdOnLocalLayoutToggle()`: existing tap and scroll-anchor mechanism; `holdOnLocalLayoutToggle()` already holds tail-follow steady across multi-frame local height changes until new transcript growth or user scroll.

## Decisions
- **Shared fold transition recipe from `PiMotion`.** Both `ActivityGroupBlock` and `ThinkingBlockBlock` use `expandVertically(animationSpec = PiMotion.standard(), expandFrom = Alignment.Top) + fadeIn(tween(PiMotion.durationQuick, easing = PiMotion.decelerate))` for unfolding and `shrinkVertically(animationSpec = PiMotion.standard(), shrinkTowards = Alignment.Top) + fadeOut(tween(PiMotion.durationFast, easing = PiMotion.accelerate))` for folding.
- **Bare-to-card chrome transition without folded overdraw.** `cardChromeAlpha` animates between `0f` and `1f` with `PiMotion.tweenQuick()`. Only when `cardChromeAlpha > 0f` is `piSurface` applied (with `surfaceAlpha = cardChromeAlpha` and `borderColor` alpha scaled by `cardChromeAlpha`); when fully folded (`cardChromeAlpha == 0f`), the block renders bare with `Modifier.clip(PiShapes.card)` and no full-width surface, preserving the `bare-working-line` contract and `BareActivityLineTest` pixel checks.
- **Header breathing in `ThinkingBlockBlock`.** Header vertical padding animates between `5.dp` (folded) and `9.dp` (expanded) with `PiMotion.standard()`.
- **Nested `ThinkingSpineItem`.** Animates `pillBg` with `PiMotion.tweenQuick()` and uses the same fold/unfold `AnimatedVisibility` for `ThinkingExpandedBody`.
- **Scroll stability.** No change to `TailFollow`: `TranscriptRowAnchor.onBeforeToggle` already calls `tail.holdOnLocalLayoutToggle()`, which suppresses layout-resize pinning until rows/revision grow or the user scrolls.
