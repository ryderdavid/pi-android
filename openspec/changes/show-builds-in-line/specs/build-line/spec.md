## Purpose

A foldable Builds card at the top of the Sessions drawer shows what is building, what waits behind it, and whether each later build contains the ones ahead. Tapping a build opens its chat.

## ADDED Requirements

### Requirement: Card only when needed
The system SHALL show the Builds card at the top of the Sessions drawer only while a build is running or waiting

#### Scenario: Card only when needed
- **WHEN** the last build finishes and none is waiting
- **THEN** the card disappears

### Requirement: Order of builds
The system SHALL list builds by project with the first one out on top, each with its state and branch

#### Scenario: Order of builds
- **WHEN** one build is running and two are waiting
- **THEN** the running build is on top and the others are numbered 2 and 3 below it

### Requirement: Missing work is visible
The system SHALL warn when a waiting build lacks the commits of a build ahead of it, or of the last build that went out

#### Scenario: Missing work is visible
- **WHEN** the second build lacks the first
- **THEN** a dashed amber line and the name of the missing build appear, and the folded header shows a warning

#### Scenario: The build ahead has gone out
- **WHEN** the first build went out and the next one still lacks it
- **THEN** the warning stays

#### Scenario: Gone out together
- **WHEN** a build goes out that contains a waiting one
- **THEN** the waiting one leaves the line

### Requirement: Open the originating chat
The system SHALL open the chat that a build came from when its row is tapped

#### Scenario: Open the originating chat
- **WHEN** the owner taps a build whose chat is known, archived or not
- **THEN** that chat opens and the drawer closes

### Requirement: Build without a chat
The system SHALL say that a build was started outside a chat and leave its row inactive

#### Scenario: Build without a chat
- **WHEN** a build is started from Terminal
- **THEN** its row reads Started outside a chat and does not respond to a tap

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
