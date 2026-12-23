## ADDED Requirements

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

## MODIFIED Requirements

### Requirement: Collapse to a bar
On a wide screen the owner SHALL be able to collapse the bench to one strip above the composer and open it again, and the choice SHALL be remembered.
#### Scenario: Question while collapsed
- **WHEN** Pi asks a question with the bench collapsed on a wide screen
- **THEN** the bar opens to show it, and Later returns the bar to its normal height
#### Scenario: Folded shut
- **WHEN** the phone is folded shut with cards on the bench
- **THEN** the status strip sums them up and a tap opens all of them in a sheet
