## Context
Studio already maps stable daemon session references to paired Android clients. The upstream app owns a process-wide engine host. Reusing its target-switch function for a mode change would shut down the terminal and lose in-flight work.

## Decisions
Keep Projects attached to its existing Navigation 3 stack and SDK pipeline. A separate Knowledge controller retains a distinct session, thread history, navigation and draft. Use the same authenticated transport with a restricted Knowledge command set and a dedicated session directory. Do not classify an administrative folder as a trusted project. Bound read-only MCP retrieval, never allow arbitrary MCP tool names from a model, and expose missing sources honestly.

Persist briefing events under the private knowledge root with an append-only status log. Validate identifiers, category, size, seed path and workspace before ingest or open. A briefing opens a new thread with its source context. Reading a card cannot start coding.

Preview promotion from server-owned conversation data. The user confirms the destination and scope before any file writes. Generate requirements and design in OpenSpec and dependent execution issues in Beads. Keep worktrees underneath the owning project. Explicit execution consent is a separate action after preparation. Bind approvals to their source and destination and reject stale or repeated approvals.

## Provider and worktree boundaries

Keep manual public web search separate from model tools. Only an explicit Search with Exa sends a query to the host's fixed Exa MCP endpoint. Clear the previous provider's input when switching sources. Scheduled external watchers are opt-in and report individual failures. Restrict GitHub queries to configured owner and repository pairs. Persist cited seed text in the private Knowledge directory.

Bind the one-use preparation nonce to the source conversation, starting commit, repository, board and branch for ten minutes. Register successful worktrees with the Mac agent so the picker can restore them after a restart. Retain the owning repository as the Beads cwd. Display only the promoted epic's graph. Reserve a session identifier without launching the SDK, and activate the project after the owner chooses Open. The first coding request requires a separate Send.

## Recovery
Reattach a dropped session by its own reference. Disable actions when a source is unavailable. Partial handoff failures must be visible and preserve pre-existing data.

## Ceramic integration

Compile the dedicated ceramic source directory with the application so it can use internal Pi controls without a dependency cycle. The model module has no Compose dependency. Reuse the chat header, user message and Send components, grouped folder rows, code viewer, sheets and dialogs. Allow compact mode switching without a second toolbar. Use Pi's reading measure and a two-card briefing layout on wide displays. Restore sheet visibility, never a pairing secret or an approval nonce, after a posture change.

## Fastmail provider

An owner-only, non-secret opt-in selects hosted Fastmail MCP. Resolve the item through 1Password Connect and check the fixed origin before sending a credential. Disable redirects. Do not allow arbitrary tool calls, recipients or calendar attendees in retrieval results. Keep the legacy local adapter when no opt-in file exists. A failed configured request must not silently switch accounts or services.
