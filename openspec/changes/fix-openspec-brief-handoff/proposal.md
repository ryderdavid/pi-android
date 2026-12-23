# Preserve approved OpenSpec plans through handoff

## Why

Pi Studio silently discards complete approved plans when repository identifiers, change names or brief fields fail validation. Owners receive quoted conversation excerpts instead of substantive planning artifacts and must discover and correct the omission themselves.

The case that exposed it: a complete brief named its repository by absolute path and its change with 49 characters. Either one alone was enough to drop the whole plan.

## What Changes

- Hand off the exact brief the owner tapped, never "whatever the latest reply contains".
- Reconcile the repository and change name openly: show the original and the replacement, and ask the owner to accept a replacement.
- Write a proposal, design, capability-specific delta specs and tasks from the approved brief.
- Say exactly which fields are missing or invalid, and create nothing until they are fixed. **BREAKING**: the quoted-excerpt "proposal only" fallback is removed.
- Run strict OpenSpec validation and the apply readiness check on the prepared change and report the result.
- Teach both Idea mode prompts the valid identifiers and the fields a complete brief needs.

## Capabilities

### New Capabilities

- `openspec-brief-handoff`: turning one approved brief into a prepared OpenSpec change, from selection to verified readiness.

### Modified Capabilities

- `cross-workspace-handoff`: an older client's new-change request is still served when its brief is complete, but no longer falls back to quoted excerpts.

## Impact

Pi Studio Android brief rendering and setup flow, remote daemon handoff protocol, OpenSpec artifact generation, Idea mode guidance and regression tests. Preserve existing isolated worktrees, Beads review dependencies and explicit owner consent.

The phone and the Mac service change together. A new phone build tells the owner to update an older Mac service instead of sending it a request it would misread.
