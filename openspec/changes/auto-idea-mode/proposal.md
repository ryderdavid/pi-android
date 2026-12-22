## Why

The Idea mode bulb is manual. Project sessions start with it off, so a design question there gets the compact guidance unless the owner remembers to tap. Scratch starts with it on, so a long implementation or goal run carries about 5k tokens of surface catalog it does not need. The mode should follow what the owner just asked for.

## What Changes

- **Automatic mode on the Mac.** Before a run starts, the host picks the guidance:
  - While a `pi-goal-loop` goal is active: the coding set (bulb off). No model call.
  - For a message the owner sends: a decision model labels it `full` (thinking, choosing, designing), `coding` (carry out work) or `plain` (quick question, thanks). `full` turns Idea mode on, `coding` turns it off, `plain` keeps the current mode.
  - On an error, a timeout (0.8 s) or an unsure answer, the mode does not change.
- **The bulb pins.** `/idea on` and `/idea off` (what the app's bulb sends) hold the mode for that conversation. `/idea auto` hands it back.
- **Coding set.** The bulb-off prompt adds `PlanReview` and `Confirm`, and says to draw only at the end of a run or when blocked on the owner.
- **Setting.** `ideaClassifier` in the daemon config: a `provider/model` id, or `off`.
- **Eval.** `idea-classifier-eval.ts` with a larger set of realistic prompts, including vague follow-ups and mixed requests.

## Capabilities

### New Capabilities
- `auto-idea-mode`: choosing the Idea mode guidance per run, pinning, and the coding set.

### Modified Capabilities
- (none)

## Impact

- `app/src/main/assets/pi-extensions/pi-android-bridge/idea.ts`, `idea-prompt.generated.ts`, `host.bundle.mjs`
- `pi-remote-daemon/src/idea-auto.ts` (new), `idea-extension.mjs`, `idea-prompt.mjs`, `a2ui-catalog.ts`, `config.ts`, `session.ts`, `server.ts` (move keeps automatic mode automatic)
- Privacy: each unpinned message the owner sends, plus the end of the previous reply, goes to the decision model's provider (OpenRouter by default). The owner approved this on 2026-12-22.
- No app change. An Auto option in the bulb's sheet is left for later. On-device sessions stay manual and get the new coding set with the next app build.
