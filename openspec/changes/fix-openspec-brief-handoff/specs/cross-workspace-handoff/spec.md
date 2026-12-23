## MODIFIED Requirements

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
