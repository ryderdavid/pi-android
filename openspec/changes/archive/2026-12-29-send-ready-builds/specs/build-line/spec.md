## ADDED Requirements

### Requirement: Ready work
The system SHALL show finished work that is in no build in Changes, and say whether it is on main or still has to be merged

#### Scenario: Ready work
- **WHEN** a chat says that its work is finished
- **THEN** its change says Ready to build and can be ticked

#### Scenario: Not yet merged
- **WHEN** its branch has commits that main lacks
- **THEN** its change says that it is not on main and how many commits, and cannot be ticked

### Requirement: Send as one build
The system SHALL give ticked work one place at the end of the line and ask one of its chats to build it from main

#### Scenario: Two together
- **WHEN** the owner ticks two entries and taps Build these 2
- **THEN** one build with both names joins the line, one chat receives one message naming both, and neither can be ticked again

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
- **THEN** its row says Merging, and once the chat stops without adding it the warning appears

### Requirement: Work that went out
The system SHALL remove ready work once a build with it went out, and list it again if that build fails or leaves the line

#### Scenario: Gone out
- **WHEN** a build that was sent with it goes out, even from a branch with copied commits
- **THEN** it is no longer listed

#### Scenario: The build failed
- **WHEN** that build fails
- **THEN** the work is listed as ready again
