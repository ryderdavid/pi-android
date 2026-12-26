## Why

When a reply ends in a yes or no question, the owner has to type or say the answer. The prompt never asks for a card there, and its rule to keep one or two sentence answers plain steers away from one. The choice card that exists needs two taps: pick a row, then Send.

## What Changes

- With the bulb on or off, a final message that asks a yes or no question ends with a `choice` block whose options are Yes and No.
- The app draws that block as a card in the conversation: the whole question, with Yes and No side by side. One tap sends the answer as the owner's message. It is not a pop-up.
- The card locks once the owner has replied in any way, also after the chat is reopened, and shows a Yes or No answer.
- A notification for a reply that ends in a choice shows the question.

## Capabilities

### New Capabilities
- (none)

### Modified Capabilities
- `auto-idea-mode`: when the yes or no card is used.
- `agent-cards`: the personal agent uses it too, never as permission.
- `generative-ui`: how it is drawn, answered and locked.

## Impact

- Mac: `idea-prompt.mjs`, `attention.ts`, tests and trigger eval. On the phone: the generated prompt and `host.bundle.mjs`.
- App: `GenSteps.kt`, `GenUiModel.kt`, `StudioChatHost.kt`, `AgentCards.kt`. An older app shows the same block as a normal choice card.
- The personal agent is taught the same card in `agent-cards.ts` (version 4 of its section); the Mac updates its instructions in Rakazo by itself.
