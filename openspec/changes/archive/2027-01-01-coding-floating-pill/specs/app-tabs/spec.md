## ADDED Requirements

### Requirement: Coding has one floating header
Sessions and Changes SHALL share one floating pill that holds their switch and their filters, with search beside it. No row of filters SHALL stand below it.

#### Scenario: A project is chosen
- **WHEN** the owner chooses a project in the drop-down Project
- **THEN** its name stands in the pill, and both Sessions and Changes show only that project until he chooses All projects

#### Scenario: Both filters of Changes fit
- **WHEN** Changes is shown and the pill has room for Project and Status
- **THEN** they stand side by side, and Status shows how many changes need the owner

#### Scenario: They do not fit
- **WHEN** the screen is too narrow or the text too large for both
- **THEN** they are one menu, Filter, which stays open while status and project are chosen
- **AND** no choice changes whether they are one menu or two

#### Scenario: Sessions are searched
- **WHEN** the search of Sessions is open
- **THEN** Project stands at the end of the search field and keeps its choice
