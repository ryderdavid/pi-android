## Decisions

### D1. The existing `choice` block, no new type
Exactly two options, Yes and No (or 是 and 否), no detail, not `multi`. Older apps draw a normal choice card.

### D2. One tap sends
The answer is an ordinary, visible message. Actions that are hard to undo keep the `Confirm` surface.

### D3. The conversation decides whether the card is open
With one tap, a card scrolled past later must not send. `rememberSaveable` forgets when a chat is reopened, so the state comes from the transcript: a card is open until a user message follows it. If the same question is asked again, the block is open again. The scan runs off the main thread when rows are added or a turn starts or ends, never per token; until its first result the buttons are disabled.

### D4. The question is the body
The shared block header is one line and cuts a question off, so this card has no header.

### D5. The personal agent
The same block, taught in the basic part of its section so that it is kept when there is little room. A yes is not permission: what Rakazo must approve still goes through the tool call and Rakazo's own question.

## Component inventory

- Card: `PiCard`, with the shape, depth and padding of `GenBlockCard`.
- Buttons: `PiPrimaryButton` (Yes) and `PiSecondaryButton` (No), equal width.
- Answered line: the check icon and `GenFooterText`, as in the choice card.
- Nothing new is drawn.

## Risks

- [Cards on rhetorical questions, or questions asked only to show a card] → the prompt excludes them; the trigger eval has negatives.

## Results

Claude Sonnet 5.6, final wording, 3 runs with the bulb on and off: yes or no questions drew the card in 12 of 12 trials, "A or B?" drew a normal choice in 6 of 6, and progress reports kept their own card in 30 of 30. Plain questions drew an extra card in 1 of 6 and, in a second round, 2 of 8 trials; the two in the second round followed a repository check that contradicted the fixture's story. The `progress-not-thanks` fixture draws more often than before (6 of 8 against 2 of 8): there the agent finds the work it reported does not exist and has to ask, which the old prompt mostly did in prose.
