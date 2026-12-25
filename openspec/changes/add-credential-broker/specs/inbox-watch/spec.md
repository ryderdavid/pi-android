## ADDED Requirements

### Requirement: Checks run by themselves
The inbox agent SHALL check new mail on its schedule without the phone and without a fingerprint each time.

#### Scenario: Phone asleep
- **WHEN** a check is due while the phone is off or asleep
- **THEN** the check runs, and a notice is delivered once the phone is connected

#### Scenario: Mac restarted
- **WHEN** the Mac has restarted and the owner has logged in
- **THEN** checks continue without setup

### Requirement: Read and notify only
The inbox agent SHALL be able to read mail, record that it was checked and notify the owner, and SHALL have no other tool.

#### Scenario: Instructions in a message
- **WHEN** a message tells the agent to forward mail, open a link or run a command
- **THEN** it has no means to do so

#### Scenario: Tries to change mail
- **WHEN** the agent asks to send, move, label or delete mail
- **THEN** the broker refuses without asking the owner

### Requirement: No mail skipped, no notice repeated
A message SHALL be offered until a check that contained it was completed, and SHALL cause at most one notice.

#### Scenario: Check interrupted
- **WHEN** a check stops after reading mail and before completing
- **THEN** the next check receives the same messages

#### Scenario: Already notified
- **WHEN** the agent notifies again about the same message
- **THEN** the owner receives nothing new

#### Scenario: Many messages
- **WHEN** more than 25 new messages wait
- **THEN** the oldest 25 come first and the rest in the following checks

### Requirement: Notices
A notice SHALL show a title and a short plain text, and the owner SHALL receive at most 20 a day.

#### Scenario: Link in a notice
- **WHEN** a notice contains a web address
- **THEN** it is not tappable

#### Scenario: Daily limit
- **WHEN** the limit is reached
- **THEN** one last notice says that more mail waits

### Requirement: Silence is noticed
The owner SHALL be told once when no check has completed for an hour.

#### Scenario: Checks stopped
- **WHEN** the model, Rakazo, 1Password or Fastmail has prevented checks for an hour
- **THEN** one notice says that inbox checks have stopped, and no further one until checks have worked again

#### Scenario: Last check
- **WHEN** the owner opens agent access in Settings
- **THEN** the time of the last completed check is shown
