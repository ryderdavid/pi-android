## REMOVED Requirements

### Requirement: Coding has one floating header
**Reason**: Changes has one Filter at every width; its two filters no longer stand side by side.
**Migration**: Replaced by "Coding has one floating pill".

## ADDED Requirements

### Requirement: Coding has one floating pill
Sessions and Changes SHALL share one floating pill that holds their switch, in the type of a page title, and one drop-down, with search beside it. No row of filters SHALL stand below it.

#### Scenario: A project is chosen
- **WHEN** the owner chooses a project
- **THEN** its name stands in the pill behind a folder, and both Sessions and Changes show only that project until he chooses All projects

#### Scenario: Changes is filtered
- **WHEN** Changes is shown, at any width
- **THEN** status and project are one menu, Filter, which stays open while both are chosen
- **AND** the pill shows a figure for each that is chosen

#### Scenario: Sessions are searched
- **WHEN** the search of Sessions is open
- **THEN** Project stands at the end of the search field and keeps its choice

### Requirement: What needs the owner is in view
While changes need the owner, Changes SHALL say how many above the stages, outside any menu, counted for the chosen project.

#### Scenario: He taps it
- **WHEN** the owner taps the number
- **THEN** only the changes that need him are shown, and one more tap shows all

#### Scenario: Nothing needs him
- **WHEN** nothing needs him and he did not ask for only these, or closed changes are shown
- **THEN** the button is not there
