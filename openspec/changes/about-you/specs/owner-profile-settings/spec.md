## Purpose
Make owner-controlled assistant personalization available from both existing settings surfaces without distributing source documents.

## ADDED Requirements

### Requirement: Owner review
The app SHALL open one About you editor from the assistant page and feed settings, accept multiple plain text or Markdown documents and show provider, progress, cancellation, draft findings, source references, scopes, edit and removal.

#### Scenario: Review
- **WHEN** the owner selects multiple valid exports
- **THEN** extraction is disclosed and nothing becomes active before approval

### Requirement: Bound access
The daemon SHALL reject general card writes and invalid uploads, scope operations to the active assistant, and honor separate Research, conversation and specialist controls.

#### Scenario: Private input
- **WHEN** Research is disabled
- **THEN** Research questions do not reach discovery

### Requirement: Feed status
The feed SHALL distinguish a successful empty check from new material and errors.

#### Scenario: No match
- **WHEN** no verified results were found
- **THEN** the feed shows the reason without claiming a new arrival
