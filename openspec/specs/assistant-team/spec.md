# assistant-team Specification

## Purpose

The assistant's specialists as the owner meets them: who there is and how he changes them, who is at work, and how he talks with whoever has the word in one shared conversation.

## Requirements

### Requirement: Changing somebody by saying it
The system SHALL turn the owner's sentence into a change of the instructions, show what would be removed and added, and save it only after he agrees.

#### Scenario: Agreed
- **WHEN** the owner agrees
- **THEN** the next work of that specialist follows the new words, and undo brings the old ones back

#### Scenario: Changed meanwhile
- **WHEN** the words were changed elsewhere since they were read
- **THEN** nothing is overwritten and the present words are shown

### Requirement: Settings of the team
The system SHALL let the owner switch a specialist off, choose its model, set how many work at once, and switch the suggestions of the decision model off.

#### Scenario: Switched off
- **WHEN** a specialist is switched off
- **THEN** the assistant gives it no new work, and its earlier conversations stay readable

#### Scenario: Suggestions off
- **WHEN** the suggestions are switched off
- **THEN** no message is sent to the decision model any more

### Requirement: Somebody new
The system SHALL create a specialist from a character, a name and what should come to it, with instructions that the owner has read first.

#### Scenario: Added
- **WHEN** the owner adds it
- **THEN** the assistant can hand work to it, within the same limits as the others

### Requirement: The owner's changes stay
The system SHALL keep what the owner changed when the crew is installed again.

#### Scenario: A release after a change
- **WHEN** the installer runs after the owner changed one specialist and removed another
- **THEN** the changed one keeps his words, the removed one stays away, and the others are updated

### Requirement: Element cards of specialists
A specialist SHALL be able to list, read and show the assistant's elements, and MUST NOT be able to make or change one. Its card SHALL be drawn in its own conversation and whole in the assistant's chat, with its photos.

#### Scenario: A long report with a card
- **WHEN** a report is longer than what is passed on and holds a card
- **THEN** words are left out and the card is whole

### Requirement: Who is at work stands beside him
While a specialist works, needs the owner or has finished within five minutes, the assistant's chat SHALL show it beside the assistant, all of the same size and at equal distances. A tap on it SHALL open its conversation.

#### Scenario: Work is handed out
- **WHEN** the assistant hands work to two specialists
- **THEN** he and both stand centred in one row, and Team stays where it was

#### Scenario: One needs the owner
- **WHEN** a specialist asks the owner something
- **THEN** it stands first after the assistant and is marked

#### Scenario: He cannot be reached
- **WHEN** the Mac cannot be reached
- **THEN** he is large and his plate says so

### Requirement: Work that is passed on has a line
Work that the assistant passes on to a conversation that is there already SHALL have the same line in his chat as new work.

#### Scenario: Something more for the same specialist
- **WHEN** he adds something to an open conversation
- **THEN** a line under his words names it and opens it

### Requirement: Whoever answers has the word
When a specialist brings back a result, it SHALL have the word: the owner's next message goes to it directly, and the row and the message box show it. This MUST NOT happen while the owner is writing or is with somebody else.

#### Scenario: Tilly answers
- **WHEN** the assistant has the word and Tilly's result arrives
- **THEN** Tilly is marked, the message box names him, and the owner's reply reaches him without the assistant

#### Scenario: Another one finishes
- **WHEN** Silverbrook finishes while the owner is with Tilly
- **THEN** the word stays with Tilly, and a line says that Silverbrook waits

### Requirement: One thread
What the owner and any of them say to each other SHALL stand in one conversation in the order in which it was said, with a line where the speaker changes.

#### Scenario: Reading back
- **WHEN** the owner scrolls up after talking with two specialists
- **THEN** both exchanges are there in their order, also after the app was started again

### Requirement: The subject decides
A message that clearly belongs to somebody else SHALL go there, and the thread SHALL say so with a way to take it back. In doubt it MUST stay where it is.

#### Scenario: He changes the subject
- **WHEN** he asks about Saturday while he is with Tilly
- **THEN** Pavo gets the message, and "Keep with Tilly" gives it back

#### Scenario: The model does not answer
- **WHEN** the small model is late or fails
- **THEN** the message goes to the one who has the word

### Requirement: A tap changes who has the word
A tap on somebody in the row SHALL give it the word and bring its work into the thread, while the row and the message box stay in place.

#### Scenario: Tap on Silverbrook
- **WHEN** the owner taps Silverbrook
- **THEN** his work stands at the end of the thread and the message box names him

### Requirement: The assistant knows what was settled
When the word leaves a specialist, the assistant SHALL hear in at most three sentences what was settled, without a turn of his.

#### Scenario: A question about it later
- **WHEN** the owner asks the assistant about it afterwards
- **THEN** he can answer without asking the specialist

### Requirement: The focused agent at the top
The assistant's chat SHALL show only the agent that the owner is talking with at the top. The others SHALL be in the Team icon, and one that has an answer or needs the owner SHALL come out of it.

#### Scenario: Somebody else is done
- **WHEN** Silverbrook finishes while the owner talks with Tilly
- **THEN** Tilly stays at the top, and Silverbrook appears beside the Team icon

### Requirement: The right pronouns
The owner SHALL be able to set the pronouns of each of the team, and the app and the agents SHALL use them.

#### Scenario: Tilly is she
- **WHEN** the owner has set Tilly to she
- **THEN** the app writes "she" and "her" about Tilly, and the assistant is told so before his next message about her

### Requirement: A job at work can be told at a glance
The Team page SHALL show a job at work with a bold title, its activity in the accent colour and an arrow, and SHALL NOT mark the names of those at work with a colour.

#### Scenario: Tilly works
- **WHEN** Tilly looks at mail
- **THEN** her job stands under "At work now" with its activity in the accent colour, and her name in the row looks like the others

### Requirement: The model has a name
The page of a specialist SHALL name the model it thinks with, also when that is the assistant's.

#### Scenario: Like the assistant
- **WHEN** Pavo has no model of his own
- **THEN** "Thinks with" shows the assistant's model, and "Like Barnacles" beside it
