## Why

An approval for the agent's browser showed Rakazo's raw arguments (`Actions: [{"kind":"fill","ref":"e11",...}]`) under "Allow Browser act?" (owner, 2026-12-26). It could not be read, so it could not be judged. The card also opened with "Checker timed out.", which says nothing to the owner, and the check should not have timed out.

## What Changes

- An approval for browser steps lists them in order, in words: what is typed, clicked or uploaded.
- When Rakazo's automatic check gave no answer, the card says so plainly.
- Steps the daemon does not fully understand stay as Rakazo wrote them.
- Rakazo's checker gets 30 seconds instead of 10 (setup repository, not this one).

## Capabilities

### New Capabilities
- (none)

### Modified Capabilities
- `agent-chat`: readable browser approvals.

## Out of Scope

- The name of the button or field: Rakazo sends only its number
- What "Always allow this tool" covers

## Impact

- Daemon: `rakazo.ts` and its tests. No app change; the card already draws rows.
