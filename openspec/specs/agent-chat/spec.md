# agent-chat Specification

## Purpose

Defines the chat with the owner's own agent in Pi Studio: how his messages, questions and approvals are shown and answered, and how the chat opens from and returns to Sessions.

## Requirements

### Requirement: Steps in the owner's words
The system SHALL show what the agent wrote about a step and SHALL NOT show the names of internal tools in the conversation.

#### Scenario: Tools without a note
- **WHEN** the agent used tools and wrote nothing about them
- **THEN** only his answer is shown

### Requirement: Rich replies
The system SHALL keep the agent taught to answer with native cards, without a setting, and SHALL draw them in his chat as the main chat does.

#### Scenario: Instructions without the cards
- **WHEN** the daemon connects and the agent's instructions lack the current section
- **THEN** the section is added once and the owner's own text is unchanged

#### Scenario: Edited at the same time
- **WHEN** the instructions change while the section is being written
- **THEN** nothing is overwritten and it is tried again later

#### Scenario: A reply with a card
- **WHEN** a reply contains a block or a surface
- **THEN** the card is drawn at full width between his words, and previews and notifications contain no source

### Requirement: Answering a card
The system SHALL send the owner's answer to a card to the agent exactly once and show it as a receipt.

#### Scenario: Tapped
- **WHEN** the owner answers a surface
- **THEN** the agent receives the action, the surface shows that it is answered, and a receipt with readable words is in the conversation, also after the app restarts

### Requirement: Permission stays with Rakazo
The system SHALL NOT teach the agent a card that looks like permission for an action.

#### Scenario: An action that needs permission
- **WHEN** the agent wants to send, spend, change or delete something
- **THEN** he is told to use Rakazo's approval, and no card replaces it

### Requirement: Small header in line
While the keyboard is open, the agent's chat SHALL show him and his name in one pill that is level with the Sessions button, with his feet on the pill's lower edge and his head above its upper edge.

#### Scenario: Writing to him
- **WHEN** the owner opens the keyboard in the agent's chat
- **THEN** the pill and the Sessions button have the same centre line, and he stands in the pill

### Requirement: Conversation behind the message box
The agent's conversation SHALL pass behind the message box at full strength up to its edge, and its newest message SHALL rest above the box, with the keyboard open or closed and however tall the box is.

#### Scenario: Scrolling
- **WHEN** the owner scrolls up in the conversation
- **THEN** text is visible right up to the box's rounded corners

#### Scenario: Newest message
- **WHEN** the conversation is at its end and the box grows or the keyboard opens
- **THEN** the whole newest message stays visible above the box

### Requirement: Agent pill in Sessions
The system SHALL show a configured agent in a floating pill at the bottom of the Sessions list, with the width, corners, height and place of the message box in his chat and with his head above its edge, and SHALL open his chat from anywhere on it. There SHALL be no pill when no agent is configured or while searching.

#### Scenario: Nothing new
- **WHEN** the owner opens Sessions
- **THEN** the pill shows his name, his latest message in one line and its time

#### Scenario: Working
- **WHEN** he is working
- **THEN** the pill says what he is doing

#### Scenario: Needs the owner
- **WHEN** he asks something or fails
- **THEN** the pill shows the status and what he said

#### Scenario: Out of reach
- **WHEN** the Mac or Rakazo cannot be reached for more than a moment
- **THEN** he loses his colour and the pill says what is wrong

#### Scenario: Last session
- **WHEN** the owner scrolls to the end of the list
- **THEN** the last row is fully visible above the pill

### Requirement: The pill becomes the message box
While the Sessions drawer moves over the agent's chat, the pill SHALL stay in place and turn into the message box as the drawer leaves, and back as it arrives, following a finger as well as a tap. The character SHALL NOT travel across the screen.

#### Scenario: Tap
- **WHEN** the owner taps the pill
- **THEN** the drawer slides away while the pill stays and becomes the message box

#### Scenario: Swipe back
- **WHEN** the owner pulls the drawer in part way over his chat and lets it go back
- **THEN** the message box begins to turn into the pill and returns, with any draft unchanged

### Requirement: The agent's words can be copied
A long press on a message in the agent chat SHALL open the same copy and selection sheet as in any other chat, without the actions that belong to a Pi session. Buttons and cards MUST keep working as before.

#### Scenario: Copy part of a reply
- **WHEN** the owner presses and holds a reply from the agent, chooses to select, marks a part and copies it
- **THEN** exactly that text is on the clipboard

#### Scenario: Question with answers
- **WHEN** the owner presses and holds the text of a question
- **THEN** the sheet opens for the question, and a tap on an answer still sends that answer

### Requirement: Clear the conversation
The agent's page SHALL let the owner clear the conversation after he confirms it, and SHALL say what is deleted and what the agent keeps.

#### Scenario: Confirmed
- **WHEN** the owner confirms
- **THEN** the conversation is deleted in Rakazo, a running answer is stopped, and the empty chat is shown with any draft unchanged

#### Scenario: Cancelled
- **WHEN** the owner cancels or goes back
- **THEN** nothing is deleted

#### Scenario: What he keeps
- **WHEN** the conversation was cleared
- **THEN** his notes, files, instructions and check-ins are unchanged

#### Scenario: Failed
- **WHEN** the Mac or Rakazo does not carry it out
- **THEN** the owner is told that the chat was not cleared and can try again

#### Scenario: Older daemon
- **WHEN** the Mac runs a daemon that cannot clear
- **THEN** the page does not offer it

### Requirement: The check stays where the model is
The daemon SHALL have the agent's actions checked by a model of the same cloud provider while he uses a cloud model, and by this Mac's model otherwise, and SHALL leave a checker alone that it did not choose.

#### Scenario: Cloud
- **WHEN** the agent uses a cloud model for one reply or until switched back
- **THEN** a model of that provider checks his actions from the first one on

#### Scenario: Back on the Mac
- **WHEN** he is back on this Mac's model
- **THEN** this Mac's model checks again, also after a failed attempt or a restart

#### Scenario: Chosen in Rakazo
- **WHEN** somebody chose another checker in Rakazo
- **THEN** it stays

### Requirement: Browser approvals in words
An approval for steps in the agent's browser SHALL list every step in order and in words, and SHALL show the service's own text whenever a step is not fully understood.

#### Scenario: Known steps
- **WHEN** the agent asks to fill in a field and click
- **THEN** the card shows the full text that is typed and that a control is clicked, without JSON

#### Scenario: Unknown or cut off
- **WHEN** a step has an unknown kind or key, or the list was cut off
- **THEN** the card shows the details as the service wrote them

#### Scenario: The automatic check gave no answer
- **WHEN** the service asks because its checker timed out or failed
- **THEN** the card says in plain words that the automatic check did not finish

### Requirement: The plate moves from step to step
The words on the assistant's plate SHALL change with a short transition, and the width of the plate SHALL follow them. While he works the plate SHALL have no outline of its own.

#### Scenario: The next step
- **WHEN** he goes from "Reading the calendar" to "Searching the web"
- **THEN** the old words leave while the new ones come in, and the plate's width moves with them

#### Scenario: He begins to work
- **WHEN** the plate changes from his name to a step
- **THEN** the words are in the accent colour, and the edge of the plate looks as it did before

#### Scenario: Animations are off
- **WHEN** Android's animations are switched off
- **THEN** the words change at once
