## ADDED Requirements

### Requirement: Fades and rings come from shared parts
Screen files SHALL NOT place their own fades or draw rings around parts, whatever was recorded before, unless the reason is written where it is done.

#### Scenario: A recorded fade is made larger
- **WHEN** a screen file places a scrim itself without a written reason
- **THEN** the guard fails, also if the file had one before
