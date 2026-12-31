## Context
AgentPagePanel and FeedFollowsSheet already own settings. Agent calls accept 4 KiB and are accessible to cards. The resident and specialists use distinct agent directories. Research runs without pi-feed.

## Decisions
Provide a dedicated authenticated /agent/about call bound to the current Pi assistant. Reserve the internal function, reject general card calls to it and keep generic limits. Stage bounded uploads only for the duration of transfer, no path from client. Disclose provider and require review. Keep the approved memory in pi-access. Host supplies opt-in recent owner questions from Research and conversations with expiry; crew uses scoped read-only context at turn time. Reuse existing feed cards and approval rules. Do not include imported facts in code or fixtures.

## Component inventory
Extend AgentPagePanel PageRow and FeedFollowsSheet using PiSheet, PiCardGroup, PiSwitchRow, PiPrimaryButton, PiTextAction, PiTextField, PiType, PiSpacing and PiTheme; Android OpenMultipleDocuments. Baselines agents/assistant-page and feed/follows. No signed board for this change.

## Risks
Invalid UTF-8, excessive requests, stale host identity, disabled scopes, repeated imports and model failures must not commit a partial profile. The selected provider can see screened text. No claim that deletion retracts prior model requests.
