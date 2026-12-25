# cross-workspace-handoff Specification

## Purpose
Lets the owner hand an existing OpenSpec change from any session to a fresh session in a chosen project, with the host enforcing authority and the client presenting review and consent.

## Requirements

### Requirement: Handoff intent is explicit
Every handoff request SHALL state whether it continues an existing change or creates a new one, and the host SHALL NOT turn one intent into the other.

#### Scenario: Continue names a missing change
- **WHEN** a continue request names a change that does not exist in the destination
- **THEN** the host rejects it and creates no change, branch, worktree or tracking issue

#### Scenario: Creation collides with an existing change
- **WHEN** a new-change request uses the name of a change, branch or worktree that already exists in the destination
- **THEN** the host rejects it with a result the client presents as "already exists" together with an offer to continue it

#### Scenario: New-change flow is preserved
- **WHEN** a client confirms a new-change request for a complete brief
- **THEN** the host prepares the isolated worktree, planning documents and tracking tasks, and starts nothing

### Requirement: Any owned session can be a source
The host SHALL accept a Chat or Code session as source only when the authenticated owner's host currently owns that session and it is idle, and SHALL NOT decide this from the form of the session identifier.

#### Scenario: Code session as source
- **WHEN** a continue request names an idle Code session owned by this host
- **THEN** the preview succeeds

#### Scenario: Session owned elsewhere
- **WHEN** a continue request names a session that is live only on a previous host process
- **THEN** the host rejects it with a result the client presents as "reopen that session first" and prepares nothing

#### Scenario: Busy source
- **WHEN** the source session is streaming or compacting
- **THEN** the host rejects the request and the client asks the owner to wait for the turn to finish

### Requirement: Destinations stay inside authorized workspaces
The host SHALL resolve the destination only through its existing workspace rules, and SHALL reject paths, links or names that lead outside the configured project root.

#### Scenario: Wrong workspace
- **WHEN** a continue request names a destination that is hidden, outside the project root, or a link leading outside it
- **THEN** the host rejects it and reads nothing from that location

#### Scenario: Same project
- **WHEN** the destination is the project the source session is already in
- **THEN** the handoff is allowed and results in a second, separate session in that project

### Requirement: Continue preview shows identity and changes nothing
A continue preview SHALL return the destination project, worktree, branch, revision, change name, task progress, pending tasks and warnings, SHALL state that nothing will be created, and SHALL NOT include conversation text.

#### Scenario: Acceptance preview from Chat
- **WHEN** the owner previews continuing a 13-task change in a project whose branch has one unpushed commit
- **THEN** the preview shows 0 of 13 tasks, the revision, the branch, an unpushed-commit warning and an empty list of things to create

#### Scenario: Preview writes nothing
- **WHEN** a continue preview is requested and then abandoned
- **THEN** the destination's files, Git state and task board are identical to before

### Requirement: Confirmation is explicit, fresh, single-purpose and safe to retry
The host SHALL provision a destination session only for an unexpired preview that the owner confirmed, SHALL reject the confirmation if the destination revision, branch or change documents changed, and SHALL return the same result when the same confirmation is repeated.

#### Scenario: Stale preview
- **WHEN** the change's task list is edited after the preview and the owner then confirms
- **THEN** the host rejects the confirmation and the client asks for a new preview

#### Scenario: Expired preview
- **WHEN** the owner confirms after the preview's validity period
- **THEN** the host rejects it and provisions nothing

#### Scenario: Connection lost during confirmation
- **WHEN** the client repeats a confirmation because the first response never arrived
- **THEN** the host returns the same session as the first time and no second session is provisioned

#### Scenario: Double tap
- **WHEN** the owner taps confirm twice in quick succession
- **THEN** exactly one destination session results

### Requirement: Continuing leaves the change, Git state and task graph unchanged
Confirming a continue handoff SHALL NOT modify any file in the destination, create or move any branch or worktree, or create, close or edit any tracking issue.

#### Scenario: Unchanged after continue
- **WHEN** a continue handoff is confirmed and the destination session is opened
- **THEN** the destination's working tree, references and task board are identical to before the preview

### Requirement: Prepared, opened and started are reported truthfully
The host SHALL report a confirmed handoff as prepared and not started, the client SHALL report it as opened only after the destination session is attached, and neither SHALL send a prompt or start work.

#### Scenario: Draft awaits the owner
- **WHEN** the destination session opens after a confirmed handoff
- **THEN** the context packet is in the composer as an unsent draft and no agent turn has run

#### Scenario: Switch fails after preparation
- **WHEN** the host prepared the session but the client could not attach to it
- **THEN** the client says it was prepared but not opened and tells the owner where to open it

#### Scenario: Original remains
- **WHEN** a handoff has been opened
- **THEN** the source session is still listed and can be reopened with its history

### Requirement: Peers with mismatched versions fail clearly
The host SHALL advertise which handoff intents it supports, the client SHALL offer continue only when it is advertised, and an unsupported request SHALL be rejected without creating anything.

#### Scenario: Older host
- **WHEN** the client is paired with a host that does not advertise continue
- **THEN** the client explains that this Mac cannot continue changes yet and offers the manual note instead of a button that fails

#### Scenario: Older host without brief selection
- **WHEN** the client is paired with a host that does not advertise brief selection and the owner opens the setup of a brief
- **THEN** the client asks the owner to update the Mac service and sends no new-change request

#### Scenario: Older client
- **WHEN** an older client sends its existing new-change request and the latest reply holds exactly one complete brief for that repository and change name
- **THEN** the host previews and prepares that brief

#### Scenario: Older client with anything else
- **WHEN** an older client sends its existing new-change request and the latest reply holds no brief, several briefs, an incomplete brief or a different change name
- **THEN** the host rejects the request and creates nothing

#### Scenario: Continue sent to a host that cannot do it
- **WHEN** a continue request reaches a host without continue support
- **THEN** the host rejects it and no planning documents, branch or worktree are created

### Requirement: A continued change can be handed over as a goal
The client SHALL let the owner choose in the continue preview whether the note is written as a goal, SHALL start with that choice off, and the note SHALL tell the agent to use the repository's own Beads board and create it when it is missing.

#### Scenario: Goal chosen
- **WHEN** the owner turns the goal on and opens the new session
- **THEN** the composer holds the unsent note starting with `/goal`

#### Scenario: Goal not chosen
- **WHEN** the owner leaves the goal off
- **THEN** the unsent note starts with the change it continues
