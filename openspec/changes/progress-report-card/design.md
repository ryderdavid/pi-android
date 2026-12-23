## Context

The owner chose direction A ("Works today") on the board `design/boards/progress-report-card`: the progress card, then the suggestion and the button beneath it.

## Decisions

### D1. Compose it; do not add a component
`Steps`, `Text` and `Button` already render, and a `Button` event already reaches the agent as `A2UI action`. A dedicated single card looks tidier but needs an app build. It can replace this later without changing when the card is drawn.

### D2. One shared section in both prompts
Progress questions are labelled `plain`, which keeps the current mode, so the card must work with the bulb on and off. One constant is used by both prompts. The classifier is unchanged.

### D3. The step travels in the action
Only an action's context is sent, so `context.step` repeats the suggested step. It also becomes the receipt ("Proceed: ..."). The suggestion's `Text` comes before the button label because the app titles an answered surface with its first `Text`.

### D4. No Proceed without something to do
Nothing left: the steps alone. Waiting on the owner: the steps and what is needed, without a button.

### D5. Proceed is not consent for guarded actions
It means "do this step". Sending, spending, scheduling and deleting keep their own confirmation.

## Risks

- [The model may skip the card or draw it for other questions] → live eval with progress and quick-question prompts, bulb on and off.
- [Prompt size with the bulb off] → kept to one example and four rules.

## Results

Claude Sonnet 5.6, project context, 2026-12-23: 48 of 48 progress prompts drew the card (47 valid on the first try), never with Proceed when finished or waiting. No progress card in 28 quick-question trials; "nice, thanks" with the bulb off drew an ordinary `choice` in 2 of 20. A `progress.proceed` action made the model run the suggested step without asking again.
