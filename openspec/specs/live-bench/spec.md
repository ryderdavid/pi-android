# live-bench Specification

## Purpose
Live cards beside the chat on a wide screen, and one bar above the composer otherwise: what they show, when they appear, and where their facts come from. They keep the state of the work in view without a model turn and without moving while the owner reads.

## Requirements

### Requirement: Bench appears for work worth showing
On a screen wide enough for two panes, the app SHALL show live cards beside the chat when the session has an active change, an open or live surface, changed files, or several pages read, and SHALL show the chat at full width otherwise.
#### Scenario: Short answer
- **WHEN** a session has only plain answers and a single finished command
- **THEN** no bench is shown and the chat keeps the full width
#### Scenario: Files changed
- **WHEN** Pi has changed a file and the step is over
- **THEN** the bench opens with the files and their added and removed lines
#### Scenario: Idea mode off
- **WHEN** Idea mode is off and the session has changed files
- **THEN** the bench still shows the running command and the changed files

### Requirement: Cards hold still while Pi answers
While a turn runs, cards already shown SHALL keep their place, and new cards SHALL only be added after them and only between steps. Cards SHALL leave or be reordered only when a turn starts or ends, or when the owner acts.
#### Scenario: New card during a turn
- **WHEN** a file is first changed in the middle of a turn
- **THEN** its card is added after the others once the step is over, and existing cards keep updating in place
#### Scenario: Text arriving
- **WHEN** an answer's text is streaming
- **THEN** the bench does not open, close or gain a card

### Requirement: One place at a time
A surface on the bench SHALL be replaced in the conversation by a one-line link that brings it into view.
#### Scenario: Surface on the bench
- **WHEN** an unanswered surface from the latest answer is on the bench
- **THEN** its place in the chat shows its title as a link and the surface is drawn once
#### Scenario: Screen folded
- **WHEN** the phone is folded shut while a surface is half filled in
- **THEN** the surface is drawn in the conversation with everything the owner entered

### Requirement: Progress on the active change
In a Mac session whose project uses OpenSpec, the app SHALL show the active change with its sections, tasks and progress as recorded in the repository, and the Beads issue of each section where one is linked.
#### Scenario: Working on a change
- **WHEN** a session claims an issue of a change or edits its files
- **THEN** the card names that change, shows its done and total tasks, and opens the section being worked on
#### Scenario: Two candidates
- **WHEN** a session has only read two changes
- **THEN** no change is presented as active
#### Scenario: Beads unavailable
- **WHEN** the project has no Beads board or it cannot be read
- **THEN** the change is shown without issues and no error interrupts the chat
#### Scenario: Task finished
- **WHEN** Pi ticks a task in tasks.md
- **THEN** the card shows it without the owner refreshing anything

### Requirement: Spec and issue disagreement
The card SHALL say when unticked tasks remain but every linked issue is closed, or when every task is ticked but a linked issue is open, and SHALL offer to have Pi check.
#### Scenario: Issues closed early
- **WHEN** a change has 7 unticked tasks and all its linked issues are closed
- **THEN** the card says so and its button asks Pi to check, and nothing is changed by the phone itself

### Requirement: What is next
When a session has looked at changes or ready issues and none is active, the app SHALL list the changes in progress and the issues that are ready.
#### Scenario: Choosing work
- **WHEN** the owner taps a ready issue
- **THEN** a draft that names the issue is placed in the composer and nothing is sent

### Requirement: Collapse to a bar
On a wide screen the owner SHALL be able to collapse the bench to one strip above the composer and open it again, and the choice SHALL be remembered.
#### Scenario: Question while collapsed
- **WHEN** Pi asks a question with the bench collapsed on a wide screen
- **THEN** the bar opens to show it, and Later returns the bar to its normal height
#### Scenario: Folded shut
- **WHEN** the phone is folded shut with cards on the bench
- **THEN** the status strip sums them up and a tap opens all of them in a sheet

### Requirement: Live test counts
While a Gradle test run started by Pi on the Mac is in progress and the listener is installed, the app SHALL show how many tests have finished and how many failed.
#### Scenario: Known total
- **WHEN** the same test task has completed before
- **THEN** the count is shown against the total of that run
#### Scenario: First run
- **WHEN** there is no earlier run
- **THEN** the count is shown without a total
#### Scenario: Listener not installed
- **WHEN** the init script is not installed
- **THEN** the card shows the running command and its time

### Requirement: Jump to the chat of a spec
Each change in the What's next list SHALL offer to open the last unarchived chat that worked on it, naming that chat, or to start a new chat when there is none.
#### Scenario: An open chat exists
- **WHEN** an unarchived chat edited the change's files or claimed one of its issues
- **THEN** the row names that chat and its button opens it, without disturbing a turn that is running there
#### Scenario: Only archived chats
- **WHEN** every chat that worked on the change is archived
- **THEN** the button starts a new chat with a draft that names the change, and nothing is sent
#### Scenario: Touched in passing
- **WHEN** a chat ran one command that names several changes
- **THEN** that command does not make it the chat of any of them
#### Scenario: Older Mac service
- **WHEN** the Mac cannot say which chats worked on a change
- **THEN** the list is shown without the buttons

### Requirement: Status strip on a narrow screen
On a narrow screen the app SHALL sum up the bench as pills in the status strip below the composer, in the same style as extension statuses, and SHALL open the cards in a sheet when one is tapped.
#### Scenario: Working on a change
- **WHEN** the phone is folded shut while Pi works on a change
- **THEN** the strip shows the tasks done, the running tests or command and the number of changed files, and no bar is drawn above the composer
#### Scenario: Beads is healthy
- **WHEN** the only Beads status is that it is enabled
- **THEN** the strip does not show it
#### Scenario: Strip hidden
- **WHEN** the owner hides the status strip
- **THEN** the bench pills are hidden with it, and come back when the strip is shown again
