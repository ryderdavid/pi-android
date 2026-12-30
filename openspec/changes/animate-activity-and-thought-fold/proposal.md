# Proposal: Animate folding and unfolding of activity and thought blocks

## Why
`ActivityGroupBlock` (Working / Completed steps) and `ThinkingBlockBlock` (Thought) currently switch between their bare folded line and expanded card abruptly via `if (expanded)`. Animating the fold and unfold in both directions makes the transition legible and continuous without jumping.

## What Changes
- Animate the vertical unfold and fold of the expanded body in both `ActivityGroupBlock` and `ThinkingBlockBlock` (including nested `ThinkingSpineItem`) using existing `PiMotion` tokens.
- Smoothly cross-fade the card surface/border chrome between the bare folded state and the expanded `piSurface` card state, and smoothly animate the collapsed second row / image strip in `ActivityGroupBlock` and header vertical padding in `ThinkingBlockBlock`.
- Keep `BareActivityLineTest` guarantees intact (bare page at right when folded, card when opened, chevron beside words) and verify intermediate animation frames in `BareActivityLineTest`.
