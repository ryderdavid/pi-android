## ADDED Requirements

### Requirement: Sessions of the assistant notify as themselves
A session that the assistant opened SHALL notify only when it waits for the owner or has stopped for good, and SHALL stand once in the list by activity, apart from Pinned.

#### Scenario: Waits
- **WHEN** it asks for approval while it is not on screen
- **THEN** one notification names it, and a tap opens it in Coding

#### Scenario: Finished
- **WHEN** it finishes with nothing open
- **THEN** nothing notifies, and Coding shows it as done
