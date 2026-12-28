## ADDED Requirements

### Requirement: Ready work
The system SHALL list finished work that is in no build below the builds in line, by project, and say whether it is on main or still has to be merged

#### Scenario: Ready work
- **WHEN** a chat says that its work is finished
- **THEN** the card lists it with its chat's name, also while nothing is building, and the folded header counts it

#### Scenario: Not yet merged
- **WHEN** its branch has commits that main lacks
- **THEN** the entry says that it still has to be merged and how many commits

### Requirement: Send as one build
The system SHALL give ticked work one place at the end of the line and ask one of its chats to merge and build it

#### Scenario: Two together
- **WHEN** the owner ticks two entries and taps Build these 2
- **THEN** one build with both names joins the line, one chat receives one message naming both, and both leave the ready list

#### Scenario: The message cannot be delivered
- **WHEN** the chat cannot take the message
- **THEN** the line is as before, the work is still listed, and the owner is told

#### Scenario: Installing
- **WHEN** the chat receives the message
- **THEN** it says that installing needs another yes

### Requirement: Merging in line
The system SHALL show a sent build that is still taking in the builds ahead of it as merging, not as a warning, while its chat is working

#### Scenario: Merging
- **WHEN** a sent build lacks a build ahead of it and its chat is working
- **THEN** its circle is dashed and the row says that it is merging, and once the chat stops without adding it the warning appears

### Requirement: Work that went out
The system SHALL remove ready work once a build with it went out, and list it again if that build fails or leaves the line

#### Scenario: Gone out
- **WHEN** a build that was sent with it goes out, even from a branch with copied commits
- **THEN** it is no longer listed

#### Scenario: The build failed
- **WHEN** that build fails
- **THEN** the work is listed as ready again
