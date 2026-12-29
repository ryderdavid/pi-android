## Why

When a card answers a question, the text around it often says everything again. The text is worth having, but it fills the chat.

## What Changes

- An answer with a card has the card first, then one or two sentences, and the full text folded behind a bold More. Less folds it again.
- The assistant, coding chats and chats on the phone are taught to mark where the full text begins.
- Text under a card in the assistant's chat stands without a bubble.

## Capabilities

### New Capabilities

- `folded-answers`: when text is folded and what never is.

### Modified Capabilities

- (none)

## Impact

- App: `ui/render/PiFoldedText.kt` (new), `AssistantTextBlock.kt`, `AgentRules.kt`, `AgentMessages.kt`, `VoiceTalk.kt`
- Daemon: `idea-prompt.mjs`, `agent-cards.ts`, `attention.ts`. The prompt on the phone is generated from the same source.
- Needs an app build and a daemon release, which wait for the owner. Either can come first.
