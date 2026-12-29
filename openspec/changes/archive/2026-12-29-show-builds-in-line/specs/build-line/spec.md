## Purpose

A foldable Builds card at the top of the Sessions drawer shows what is building, what waits behind it, and whether each later build contains the ones ahead. Tapping a build opens its chat.

## ADDED Requirements

### Requirement: Order of builds
The system SHALL list builds by project with the first one out on top, each with its place and state

#### Scenario: Order of builds
- **WHEN** one build is running and two are waiting
- **THEN** the running build comes first and the others follow as #2 and #3

### Requirement: Missing work is visible
The system SHALL warn when a waiting build lacks the commits of a build ahead of it, or of the last build that went out

#### Scenario: Missing work is visible
- **WHEN** the second build lacks the first
- **THEN** its row names the missing build as a warning

#### Scenario: The build ahead has gone out
- **WHEN** the first build went out and the next one still lacks it
- **THEN** the warning stays

#### Scenario: Gone out together
- **WHEN** a build goes out that contains a waiting one
- **THEN** the waiting one leaves the line

### Requirement: The way to the originating chat
The system SHALL lead from a build in Changes to the chat it came from

#### Scenario: Open it
- **WHEN** the owner opens the change of a build whose chat is known, archived or not
- **THEN** its detail lists that chat and a tap opens it

### Requirement: Build without a chat
The system SHALL say that a build was started outside a chat

#### Scenario: Build without a chat
- **WHEN** a build is started from Terminal
- **THEN** its row reads Started outside a chat and offers no request to a chat

### Requirement: Ask for the missing work
The system SHALL send a request to the originating chat to add the missing build

#### Scenario: Ask for the missing work
- **WHEN** the owner taps Ask this chat to add it
- **THEN** that chat receives a message naming the missing build, and the button says that it was asked

### Requirement: Refuse an outdated release
The system SHALL refuse a release that lacks a build already shipped or ahead of it in line

#### Scenario: Refuse an outdated release
- **WHEN** the release script starts on such a commit
- **THEN** it stops before building and names what is missing

### Requirement: Interrupted builds
The system SHALL remove a running build from the line when its process is gone or it fails

#### Scenario: Interrupted builds
- **WHEN** a build is killed before it reports its end
- **THEN** it is no longer shown as building
