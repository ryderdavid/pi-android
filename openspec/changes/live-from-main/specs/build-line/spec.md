## ADDED Requirements

### Requirement: What lands goes live
What lands on `main` SHALL go live without a question: a change of the app is built and installed on the owner's phone, a change of the service is rolled out. A landing that changes neither SHALL release nothing.

#### Scenario: Several landings
- **WHEN** more work lands while a release is being made
- **THEN** the next release is made from the newest `main` and has all of it

#### Scenario: Only a plan
- **WHEN** a landing changes only plans, drawings, notes or tests
- **THEN** nothing is built or rolled out

### Requirement: A broken release does not reach him
An app that does not start on the test phone SHALL NOT be installed on his. A service that does not pass its checks SHALL leave the one before it in place. The chat that landed the change SHALL be told.

#### Scenario: The app ends when it starts
- **WHEN** the signed app ends within seconds on the test phone
- **THEN** his phone keeps the app it has, and nothing is tried again until something new lands

### Requirement: He is not interrupted while he writes
An installation SHALL wait while the app is open with the keyboard up, at most three minutes, and for a phone that is away until it is back.

#### Scenario: Away
- **WHEN** the phone cannot be reached and two more changes land
- **THEN** it gets one installation with all of them when it is back

### Requirement: It can be stopped and taken back
The owner SHALL be able to pause releases, and to take a change back by reverting it on `main`.

#### Scenario: Paused
- **WHEN** releases are paused and work lands
- **THEN** nothing goes out until they are resumed, and then the newest `main` does
