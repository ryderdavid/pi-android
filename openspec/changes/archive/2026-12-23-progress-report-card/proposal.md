## Why

When the owner asks "update?" or "where are we?", the answer is prose, and the go-ahead has to be typed on a phone. The owner asked for a card with what is done, a suggested next step and a Proceed button (pia-326).

## What Changes

- Both Idea mode prompts teach one progress report card, composed from components the app already draws: `Steps`, `Text` and `Button` in a `Column`.
- Progress questions become an explicit exception to "keep short answers plain", with the bulb on or off.
- Tapping Proceed sends `progress.proceed` with the suggested step. No button is drawn when nothing is left or the work waits on the owner.
- The trigger eval gains progress-report prompts and can check that a component is absent.

## Capabilities

### New Capabilities
- (none)

### Modified Capabilities
- `auto-idea-mode`: adds the progress report card to both prompts.

## Impact

- `pi-remote-daemon/src/idea-prompt.mjs`, its tests and `scripts/idea-trigger-eval.ts`
- `idea-prompt.generated.ts` and `host.bundle.mjs` (regenerated), and the golden gallery
- No app change for Mac sessions; they need a daemon release. On-device sessions get the card with the next app build.
