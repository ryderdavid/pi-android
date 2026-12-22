## Context

`registerIdeaMode()` (`idea.ts`) already writes `systemPromptOptions.sections.idea_mode` in `before_agent_start` and publishes the `idea` status the app draws the bulb from. Pi 1.10 awaits that handler and gives extensions `ctx.modelRegistry.classify()`.

## Decisions

### D1. Decide inside `before_agent_start`
The handler sees the expanded prompt, knows whether a user message or an extension started the run, and changes the section for that same run. `registerIdeaMode()` takes an optional `auto(event, ctx, on)` that returns `true`, `false` or `undefined` (keep). The on-device host passes none and stays manual.

### D2. Goal runs use the goal-loop flag
`globalThis[Symbol.for('pi-goal-loop.active')]()` is true while a goal is set. Checked first, for every kind of run. Other runs started by extensions (background jobs, notes) keep the mode and are not classified.

### D3. Three labels, and `plain` keeps the mode
Switching to full adds about 5k tokens, and on some models misses the prompt cache. A quick question in the middle of a design talk should not cause two switches. A label also needs a probability of at least 0.6 to change anything.

### D4. Input is bounded
`state` holds the message (first 1,500 and last 2,500 characters when longer) and the last 800 characters of the previous assistant text, so "yes, do it" can be judged. No tool output, files, system prompt or images.

### D5. Fail to the current mode
0.8 s limit, enforced by a race as well as the abort signal. A missing model, missing credentials, an error or a thrown exception all mean "keep". Nothing is shown to the owner.

### D6. Pinning reuses the `idea.mode` entry
Manual entries stay `{on}` and pin. Automatic ones are `{on, auto: true}`. Older hosts read only `on`, so files stay compatible, and conversations toggled before this change count as pinned. A move out of Scratch copies the entries; a conversation without one gets `{on, auto: true}`, so a move does not pin.

### D7. Model
`openrouter/~typesafe/jev-latest`: right on 16 of 16 in a first look, and the lowest median delay (255 ms) of six. A larger set (`idea-classifier-prompts.json`: 64 prompts with short replies, mixed requests and A2UI actions, labelled before any model ran) gave 64/64, then 192/192 over three runs, median 120 ms, none over 0.8 s, about $0.01 per 1,000 messages. `gemini-decision-2` and `nemotron-3.5-decision-8b` also got 64/64; `gpt-6-luna-decisions` 61, `d1-latest` 57, `pplx-decider-flash` 48. So Jev is the default, on, at 0.6.

### D8. Lists go in the data model
Teaching `PlanReview` in the coding set showed that Claude Sonnet 5.5 often forgets the `]` of `components` when a long step list is nested inside it (0 of 16 valid in one ordering). The examples now bind the list (`"steps":{"@path":"/steps"}`) and put it in `dataModel`: 7 of 8 valid in the project eval, against 2 of 4 before this change. The app draws the taught examples (gallery cases 33 to 35, rendered on the A35). Bulb-off recall is unchanged (12 of 16) and there were no false draws in 10 coding and quick-question trials.

## Risks

- [Message text goes to another provider] → documented; `ideaClassifier: "off"` or a pin stops it.
- [Up to 0.8 s before the first token] → bounded, and nothing for pinned conversations and goal runs.
- [Wrong label] → one tap pins; the coding set still draws the common blocks.
