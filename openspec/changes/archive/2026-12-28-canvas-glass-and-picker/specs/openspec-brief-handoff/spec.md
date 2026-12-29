## ADDED Requirements

### Requirement: The chosen repository is in sight
When the list of repositories is long, the setup SHALL show the chosen repository above the search and the list, and SHALL say so when none is chosen.

#### Scenario: Chosen by the brief
- **WHEN** the setup opens with a repository that is far down the list
- **THEN** it is shown as chosen above the list without scrolling the list

#### Scenario: Another one is chosen
- **WHEN** the owner taps another repository
- **THEN** it takes the place above the list, and the list keeps its order and position
