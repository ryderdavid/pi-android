## ADDED Requirements

### Requirement: Sessions work on the latest main
A session that the assistant opened SHALL begin at the latest `main` and bring finished, tested work back onto it.

#### Scenario: The local main is behind
- **WHEN** the remote `main` is ahead of the one on the Mac
- **THEN** the session begins at the remote one

#### Scenario: Finished
- **WHEN** its work is finished and green
- **THEN** it is told to land it without asking, and to ask before it installs or releases

#### Scenario: Text from outside
- **WHEN** its text came from mail, pages or files
- **THEN** it is told to ask the owner before it lands

#### Scenario: What is left
- **WHEN** its result is told
- **THEN** only files that differ from `main` are counted, and none when all of it landed
