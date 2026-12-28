## ADDED Requirements

### Requirement: The list of projects recovers
The app SHALL keep the last list of projects of the computer and ask again after a failure while Sessions is open.

#### Scenario: The first request fails
- **WHEN** the request fails when Sessions opens and the computer answers later
- **THEN** sessions of other projects open without leaving the page

#### Scenario: Opened again without a connection
- **WHEN** the list was read before and the next request fails
- **THEN** the known list is used
