## MODIFIED Requirements

### Requirement: Everything made is in one place
The app's bar SHALL offer Artifacts, a gallery of the spaces, reports and cards made for the owner, with a preview and a name of at most three words for each. Cards that only ask something MUST NOT be in it.

#### Scenario: After the conversation was cleared
- **WHEN** the owner clears the conversation and opens the gallery
- **THEN** what was made before is still there

#### Scenario: Shown several times
- **WHEN** the assistant shows the same space or card again
- **THEN** it is in the gallery once, at the time it last changed
