## Why

Rakazo offers "Always allow this tool" on many approvals, but Pi Studio hides it, so the owner approves the same harmless tool again and again. The owner decided on 2026-12-25 that it should be shown, but never for payments.

## What Changes

- An approval of an ordinary tool shows "Always allow this tool" below Approve and Refuse, or "these tools" or "this site" where that is what Rakazo would allow.
- Afterwards the card says what is now always allowed and where in Rakazo to undo it.
- A payment never has it, and neither does a card the daemon does not know.

## Capabilities

### New Capabilities
- (none)

### Modified Capabilities
- `agent-chat`: the standing answer.

## Out of Scope

- Fewer approvals for one purchase, which only Rakazo can change
- Rakazo's answers for every site and for email recipients
- Listing or removing rules in Pi Studio
- Connectors (`add-agent-connectors`), which take this over

## Impact

- Daemon: `rakazo.ts`, `agent-link.ts`, their tests and the contract suite.
- App: `AgentModels.kt`, `AgentMessages.kt`. An older app or daemon shows the two buttons as before.
