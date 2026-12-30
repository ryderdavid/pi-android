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

### Requirement: A session keeps its chat
The record of a session SHALL stay with the chat that it was opened with, whatever an older daemon writes about another chat in the same worktree.

#### Scenario: Another chat in the worktree
- **WHEN** an older daemon records the end of a second chat there as the end of the session
- **THEN** the row keeps its state and leads to its own chat, and that chat can still report

### Requirement: A reply arrives wherever the session is
A reply of the assistant to a coding session SHALL reach it also while an older daemon has it. It MUST NOT be lost, and the assistant SHALL be told truthfully whether it arrived or waits.

#### Scenario: Idle on an older daemon
- **WHEN** the session is idle there and the newer daemon is full
- **THEN** the newer daemon ends its longest idle chat, takes the session over and delivers the reply

#### Scenario: Working on an older daemon
- **WHEN** the session works there
- **THEN** the reply is kept, also over a restart, and delivered when the session can be taken over

#### Scenario: Nothing can be ended
- **WHEN** every chat of the newer daemon is in use
- **THEN** none is ended, and the session stays where it is until there is room

### Requirement: A handoff is one line in his chat
The assistant's chat SHALL show a coding session as one line under his words, with how it stands now. Messages between him and the session, and reports, MUST NOT appear there.

#### Scenario: Handed over
- **WHEN** he has opened a session
- **THEN** the line names it, and pressing it opens the coding chat

#### Scenario: They talk
- **WHEN** the session asks him something and he answers
- **THEN** his chat, its unread mark and its notifications stay as they were

### Requirement: They talk without the owner
After the owner has allowed a session, it and the assistant SHALL be able to write to each other without a question to him. The assistant's word MUST NOT count as the owner's approval.

#### Scenario: A question
- **WHEN** the session asks and ends its turn
- **THEN** it counts as working, and the answer starts its next turn

#### Scenario: No answer
- **WHEN** ten minutes pass
- **THEN** the session is told to go on without one

#### Scenario: In circles
- **WHEN** 20 messages went by without a word of the owner
- **THEN** both are refused until he writes in the coding chat or lets them go on

### Requirement: The owner sees and stops it
The coding chat SHALL show that they are connected and what they said, and let him pause, resume and end it.

#### Scenario: Paused
- **WHEN** he pauses
- **THEN** nothing is delivered to either side until he resumes, and replies are kept

### Requirement: A short approval that unfolds
The approval of a coding session SHALL show, folded, the name, the project, the summary and the buttons in less than one screen of the cover display, whatever the length of the handover. Each part SHALL unfold in place with its markdown drawn. Without a summary the title SHALL stand there, never the long text.

#### Scenario: A long handover
- **WHEN** the handover fills all its fields
- **THEN** the folded card is as high as for a short one

### Requirement: What is approved is what is sent
The owner SHALL be able to read the exact first message of the session before he decides, and the session MUST receive that text unchanged.

#### Scenario: Read and approved
- **WHEN** the owner unfolds the exact text and approves
- **THEN** the first message of the session is that text, character for character

### Requirement: Evidence loads nothing
Text from outside in the approval MUST NOT make the phone load a picture.

#### Scenario: A picture in a mail
- **WHEN** the evidence holds a markdown picture
- **THEN** its address is shown and not fetched

### Requirement: Buttons as light as elsewhere
Buttons in the coding sessions card SHALL have the size of those in Feed and the builds card. Their touch area SHALL be at least 48 dp high, and their text SHALL NOT be cut when the text size is large.

#### Scenario: Tap beside the drawn button
- **WHEN** the owner taps just above the drawn edge of a button
- **THEN** the button is pressed

#### Scenario: Large text
- **WHEN** the text size is doubled
- **THEN** the button grows with its text

### Requirement: The frame of the lists around it
The coding sessions card SHALL have the frame, ground and dividers of the builds card and the session lists.

#### Scenario: Beside the builds card
- **WHEN** both are on the page
- **THEN** their corners, edges and ground are the same

### Requirement: No glow in lists
The main buttons of the coding sessions card, Builds and Feed cards SHALL have the lit surface of the send button and draw nothing outside their own shape.

#### Scenario: Close to a divider
- **WHEN** a divider or the edge of the card is close below such a button
- **THEN** the ground between them is even, and nothing is cut
