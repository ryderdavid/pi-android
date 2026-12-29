## ADDED Requirements

### Requirement: The start bar defaults to Scratch
On the Mac, the start bar SHALL name Scratch unless the owner picked a project in it or filtered the list to one. After a chat was started the choice made in the bar SHALL be forgotten.

#### Scenario: A project's chat is open
- **WHEN** a chat of a project is open and the owner starts a chat from the unfiltered list
- **THEN** it starts in Scratch

#### Scenario: Filtered
- **WHEN** the list shows only one project
- **THEN** the bar names that project
