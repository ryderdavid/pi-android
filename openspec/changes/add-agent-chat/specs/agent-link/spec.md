## Purpose

Add the owner's Rakazo assistant to Pi Studio as one ongoing chat at the top of Sessions, with its own minimal screen, live replies, unprompted messages, approvals and an animated character whose page opens when tapped. The Mac daemon holds the Rakazo sign-in and relays everything to the phone.

## ADDED Requirements

### Requirement: Mac keeps the agent connected
The system SHALL keep one signed-in Rakazo connection on the Mac and restore it without the owner

#### Scenario: Mac keeps the agent connected
- **WHEN** the daemon, Rakazo or the network restarts
- **THEN** the connection returns and missed messages appear once and in order

### Requirement: Sign-in stays on the Mac
The system SHALL store the Rakazo session in an owner-only file and never send it to the phone or write it to logs

#### Scenario: Sign-in stays on the Mac
- **WHEN** the phone loads the agent chat
- **THEN** no response or log line contains a Rakazo credential

### Requirement: Expired sign-in
The system SHALL report that Rakazo needs a new sign-in without retrying in a loop

#### Scenario: Expired sign-in
- **WHEN** Rakazo rejects the stored session
- **THEN** the agent chat says that sign-in is needed on the Mac and keeps the loaded history readable

### Requirement: Untested version
The system SHALL identify the Rakazo version and flag one that this build was not tested with

#### Scenario: Untested version
- **WHEN** Rakazo reports a revision or build other than a supported one
- **THEN** the agent page shows that the version is untested and names that revision or build
