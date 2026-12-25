## ADDED Requirements

### Requirement: Sessions show what each chat is on
Each Mac chat's row in Sessions SHALL show the spec and the claimed bead the chat is on, on a line of their own, and SHALL show no such line when neither is known.
#### Scenario: Spec and bead
- **WHEN** a chat claimed a bead that belongs to an open change
- **THEN** its row names the change and the bead's id
#### Scenario: Bead without a spec
- **WHEN** a chat claimed a bead that belongs to no open change
- **THEN** its row shows the bead's title and id
#### Scenario: Claimed by a later chat
- **WHEN** another chat claims the same bead later, or the bead is closed
- **THEN** the first chat's row no longer shows it
#### Scenario: Touched in passing
- **WHEN** a chat only closed, edited or listed a bead
- **THEN** its row does not show that bead
#### Scenario: Work finished
- **WHEN** the change a chat worked on last has no open tasks or is archived
- **THEN** its row shows no spec
#### Scenario: Older Mac service
- **WHEN** the Mac cannot say what chats are on
- **THEN** the rows are shown as before
