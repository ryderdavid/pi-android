## MODIFIED Requirements

### Requirement: The result comes back
The assistant's chat SHALL hold a single card for his coding sessions, changed where it stands. Full reports SHALL reach him as undrawn information.

#### Scenario: Three sessions
- **WHEN** three sessions change one after another
- **THEN** there is one card with three sessions and no other new line

#### Scenario: Finished
- **WHEN** a session ends and leaves nothing open
- **THEN** its name joins the last line of the card, and the assistant has its report

#### Scenario: All at work
- **WHEN** nobody is waited for
- **THEN** the card folds to a line, and a tap unfolds it

#### Scenario: Earlier messages
- **WHEN** a conversation has messages from before the card
- **THEN** they look as they did

## ADDED Requirements

### Requirement: Plain words in a row
A waiting row SHALL hold no more than two sentences, written to its reader. Checks and open points SHALL need a tap.

#### Scenario: Nothing written
- **WHEN** a session leaves out this text
- **THEN** name and status are all that shows

#### Scenario: Pending step
- **WHEN** a command waits for approval
- **THEN** the row names the command and leads to the question, and the command still waits

### Requirement: Calling for attention
The card SHALL come down and notify once per new wait, and SHALL otherwise change silently.

#### Scenario: Work resumes
- **WHEN** a waiting session begins a turn
- **THEN** the card keeps its place without a notification

#### Scenario: Daemon restarts
- **WHEN** the daemon starts again
- **THEN** card, place and announced waits are as before

### Requirement: Only confirmed ends count
Work in any daemon SHALL show as working. An end without a result SHALL alter the status alone during its first ten minutes.

#### Scenario: Older daemon errs
- **WHEN** an older daemon repeatedly records an end for work in a newer one
- **THEN** nothing in the chat changes

#### Scenario: Chat opened again
- **WHEN** work goes on in a chat that was opened again
- **THEN** it shows as working

### Requirement: Straight to the place
A row's button SHALL open its chat, board, checklist or approval, and Back SHALL restore the reader's position.

#### Scenario: Gone
- **WHEN** nothing is there any more
- **THEN** the app says that and stays
