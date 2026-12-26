## Why

Rakazo's automatic check used Qwen on this Mac even while the agent answered with a cloud model, and timed out when the Mac was busy. The owner decided (2026-12-26): "If it's a cloud model, use a cloud model. If it's a local model, use a local model."

## What Changes

- While the agent uses a cloud model, a fast model of the same provider checks his actions.
- Back on this Mac's model, Qwen checks again, so nothing of a local run leaves the Mac for the check.
- A checker that somebody chose in Rakazo is left alone.

## Capabilities

### New Capabilities
- (none)

### Modified Capabilities
- `agent-chat`: the checker follows the model.

## Out of Scope

- A checker per agent, which Rakazo does not have

## Impact

- Daemon: `rakazo.ts`, `agent-model.ts`, `agent-link.ts` and tests. No app change.
