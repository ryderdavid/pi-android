## ADDED Requirements

### Requirement: Prose takes priority over question buttons
The system SHALL deliver the owner's own words as the controlling answer to an ordinary question without requiring a tap, inferring a button, or granting protected consent.

#### Scenario: Reply outside the choices
- **WHEN** a single ordinary selection waits and the owner sends a different answer
- **THEN** the agent receives the exact words once and the old selection no longer blocks progress or accepts taps

#### Scenario: Correct a tap
- **WHEN** the owner qualifies or contradicts a button answer in prose
- **THEN** the agent follows the prose for remaining work and identifies anything already carried out

#### Scenario: Permission is separate
- **WHEN** an explicit authorization or secret is requested
- **THEN** ordinary prose does not grant access or populate a protected field
