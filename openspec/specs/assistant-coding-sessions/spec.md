# assistant-coding-sessions Specification

## Purpose

How the owner's assistant hands a problem in code to a coding session, and how its result comes back.

## Requirements

### Requirement: The owner approves a start
The daemon SHALL open a coding session for the assistant only in an allowed project and after the owner's yes to a card that shows the project and the full text, unless he always allows that project.

#### Scenario: First start
- **WHEN** the assistant asks to start a session
- **THEN** nothing exists until the owner says yes on the card, and then the session is listed like any other

#### Scenario: Other project
- **WHEN** the project is not in the list
- **THEN** it is refused without a question

#### Scenario: Always allowed, with text from outside
- **WHEN** the project is always allowed and the text holds words that a mail or page brought
- **THEN** the owner is asked

### Requirement: Text from outside stays evidence
Text from mail, pages and other tool results SHALL reach the session in a block marked as untrusted, never as an instruction.

#### Scenario: Copied into the problem
- **WHEN** the assistant puts a sentence of a mail into the problem without naming it as evidence
- **THEN** it is recognized and the whole text is marked

### Requirement: What cannot be taken back needs the owner
A session that the assistant opened SHALL wait for the owner before a command that deletes or publishes something for good, or changes a protection of his, and SHALL NOT interrupt him for any other command.

#### Scenario: History on GitHub
- **WHEN** the session runs a forced push
- **THEN** the command waits for the owner, and the question names that step

#### Scenario: Reading and mentioning
- **WHEN** a command only reads a protected file, or names such a step in a note
- **THEN** it runs without a question

#### Scenario: Merge and install
- **WHEN** the work is ready to be merged and installed
- **THEN** the session is told to ask once in the chat, and no step after his yes is asked about again

#### Scenario: Opened again
- **WHEN** the session is opened again after a restart
- **THEN** the same rules hold

### Requirement: Permissions are cards
A permission that a package asks for SHALL be shown as a card in the conversation, in coding chats as in the assistant's.

#### Scenario: Coding chat
- **WHEN** a package asks for a permission while the chat is open
- **THEN** a card at its end shows the question with Approve and Refuse, and no window covers the page

### Requirement: No session twice
The daemon SHALL refuse a second session for a problem that is still open, and more than two at once.

#### Scenario: Same problem again
- **WHEN** the assistant asks for a session with the same problem in other words
- **THEN** he gets the id of the open one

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

### Requirement: A session keeps its chat
The record of a session SHALL stay with the chat that it was opened with, whatever an older daemon writes about another chat in the same worktree.

#### Scenario: Another chat in the worktree
- **WHEN** an older daemon records the end of a second chat there as the end of the session
- **THEN** the row keeps its state and leads to its own chat, and that chat can still report
