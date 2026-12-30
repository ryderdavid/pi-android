# assistant-crew Specification

## Purpose

How the assistant hands work to specialists: who gets it, how it comes back, and what a specialist may not do. How the owner meets them is in assistant-team.

## Requirements

### Requirement: Handing work to a specialist
The system SHALL let the assistant hand work to a specialist of the roster with a written brief and SHALL leave him free at once.

#### Scenario: A new subject
- **WHEN** the owner asks for something that belongs to a specialist
- **THEN** the assistant answers with a short sentence, a row with that specialist's character stands under it, and the owner's next message is answered while the work goes on

#### Scenario: The same work again
- **WHEN** the assistant starts work that an open side conversation already has
- **THEN** no second one is started and he is told which one has it

#### Scenario: No roster
- **WHEN** the roster is missing or cannot be read
- **THEN** the assistant works as before, without specialists

### Requirement: A suggestion, not a decision
The system SHALL suggest to the assistant whom a new message belongs to, and SHALL work without the suggestion.

#### Scenario: The decision model does not answer
- **WHEN** it is switched off, unsure, late or fails
- **THEN** the message goes to the assistant unchanged and without a noticeable wait

### Requirement: Stepping into a side conversation
The system SHALL let the owner open a side conversation, read it, write in it, answer its questions and stop it.

#### Scenario: Written while its process has ended
- **WHEN** the owner writes in a finished side conversation
- **THEN** it goes on with everything that was said before

#### Scenario: What the owner discusses there
- **WHEN** a turn that the owner began there ends
- **THEN** the assistant takes no turn of his own because of it, unless the specialist reports it back

### Requirement: One stance for every character
The system SHALL draw every specialist as tall as the assistant, with the circle around the head and the feet below it, and without changing the picture's proportions.

#### Scenario: A short character
- **WHEN** a specialist's picture is shorter than the assistant's
- **THEN** its head is in the middle of the circle as his is, in the header and in the rows

### Requirement: Reporting back
The system SHALL bring what a specialist found into the assistant's chat once, under the specialist's name and character.

#### Scenario: Something is left to do
- **WHEN** the assistant said what he will do with the result
- **THEN** he goes on by himself as soon as every result he waits for is there

#### Scenario: A question
- **WHEN** a specialist cannot go on without the owner
- **THEN** the row says so and the owner is told

### Requirement: Limits of a specialist
The system SHALL NOT give a specialist any tool that sends, pays, signs in, uses the browser, plans later work or changes the assistant, and SHALL NOT take the assistant's brief for the owner's words.

#### Scenario: A side conversation needs to send
- **WHEN** the work ends in a message to somebody
- **THEN** the specialist brings back the text, and sending is up to the assistant and the owner's yes

### Requirement: Private crew
The system SHALL read names, instructions and artwork of the crew from the Mac and SHALL NOT contain them.

#### Scenario: Artwork is missing
- **WHEN** a specialist has no artwork
- **THEN** the assistant's own character is shown
