## MODIFIED Requirements

### Requirement: The result comes back
Coding SHALL show the state of every session that the assistant opened, at the top of its list. The assistant's chat SHALL hold only the approval of a start and one button to the session, which does not change. No report SHALL enter his conversation or start a turn; he gets the latest one in full when he asks for the status.

#### Scenario: Three sessions
- **WHEN** three sessions change one after another
- **THEN** there is one card in Coding with three sessions, and no line in the assistant's chat

#### Scenario: Finished
- **WHEN** a session ends and leaves nothing open
- **THEN** its name joins the last line of the card, and its report waits until the assistant asks

#### Scenario: Through every state
- **WHEN** a session works, waits for approval, is ready to try, finishes and fails
- **THEN** each state shows in Coding, and the assistant's chat and conversation stay as they were

#### Scenario: Asked
- **WHEN** the assistant asks for the status of a session that works again after a report
- **THEN** he gets that report with its result, tests and open points, and that it works again

#### Scenario: All at work
- **WHEN** nobody is waited for
- **THEN** the card folds to a line, and a tap unfolds it

#### Scenario: Earlier messages
- **WHEN** a conversation has messages about sessions from before
- **THEN** those that were drawn look as they did, and the others stay hidden

### Requirement: Plain words in a row
A waiting row SHALL hold no more than two sentences, written to its reader. Checks and open points SHALL need a tap.

#### Scenario: Nothing written
- **WHEN** a session leaves out this text
- **THEN** name and status are all that shows

#### Scenario: Pending step
- **WHEN** a command waits for approval
- **THEN** the row names the command and leads to the question, and the command still waits

#### Scenario: Result
- **WHEN** the owner unfolds a finished session
- **THEN** its result, checks and open points are there

### Requirement: Calling for attention
A session SHALL notify once per new wait, under its own name, and a tap SHALL open it in Coding. Finished work SHALL be silent. A row SHALL stay for as long as the session waits.

#### Scenario: Looked at and left
- **WHEN** the owner opens a waiting session and leaves without an answer
- **THEN** its row is still there and nothing notifies again

#### Scenario: Work resumes
- **WHEN** a waiting session begins a turn
- **THEN** it shows as working without a notification

#### Scenario: Daemon restarts
- **WHEN** the daemon starts again
- **THEN** the rows are as before and no wait notifies again

### Requirement: Only confirmed ends count
Work in any daemon SHALL show as working. An end without a result SHALL alter the status alone during its first ten minutes.

#### Scenario: Older daemon errs
- **WHEN** an older daemon repeatedly records an end for work in a newer one
- **THEN** its row stays as it was

#### Scenario: Chat opened again
- **WHEN** work goes on in a chat that was opened again
- **THEN** it shows as working

### Requirement: Straight to the place
A row's button SHALL open its chat, board, checklist or approval. Back SHALL lead to the list, or to the reader's position in the assistant's chat if he came from a button there.

#### Scenario: Gone
- **WHEN** nothing is there any more
- **THEN** the app says that and stays

#### Scenario: Button in the assistant's card
- **WHEN** the owner follows one and goes back
- **THEN** he is where he was in the assistant's chat
