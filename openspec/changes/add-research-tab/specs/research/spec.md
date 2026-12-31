## ADDED Requirements

### Requirement: Research has a session of its own
Research SHALL keep its conversation, scroll position, draft and running turn apart from those of Coding.

#### Scenario: Both at work
- **WHEN** a coding turn runs and the owner asks something in Research
- **THEN** both go on, and each tab shows its own

#### Scenario: Change and come back
- **WHEN** the owner writes half a question, opens Coding and returns
- **THEN** the draft and the place in the answer are as he left them

#### Scenario: One is stopped
- **WHEN** the owner stops the answer in Research
- **THEN** the coding turn goes on

### Requirement: Research opens ready for a question
Research SHALL show a message box and the earlier answers with their conclusions. Its tab tapped again SHALL lead to the list, and from the list to the message box with the keyboard.

#### Scenario: An answer is still being worked on
- **WHEN** a question of the list is still running
- **THEN** its row says so in the place of the conclusion

### Requirement: Four levels in three services
The owner SHALL choose a service and one of four levels. The choice SHALL stay until he changes it, and SHALL be changeable during a conversation.

#### Scenario: A model is missing
- **WHEN** the model of a level is not available
- **THEN** the level says so, and no other model is used in its place

#### Scenario: Gemini
- **WHEN** a Gemini level is chosen
- **THEN** the request goes through the Gemini API key

### Requirement: An answer can be taken further
After an answer Research SHALL offer its sources, a deeper try one level up unless it was the highest, a second opinion by another service, saving to notes, and going on in a coding project.

#### Scenario: Second opinion
- **WHEN** the owner asks Gemini for a second opinion on Claude's answer
- **THEN** Gemini's answer follows in the same conversation, and both name their service and level

### Requirement: A limit does not lose the question
When a service refuses because of a limit, Research SHALL keep the question, say when the service answers again if that is known, and offer the other services.

#### Scenario: Send it elsewhere
- **WHEN** Claude is at its limit and the owner chooses ChatGPT
- **THEN** the same question is answered by ChatGPT without being typed again

### Requirement: A research session is about looking things up
A research session SHALL have web, notes, mail, calendar, MCP servers and running code, and SHALL NOT load coding rules, task tracking, goals or the assistant's learning.

#### Scenario: Running code
- **WHEN** a question needs a calculation
- **THEN** the session can run code for it

### Requirement: A new question does not wait for a session
The Mac SHALL keep one unused research session ready and SHALL start the next one when it is taken. It SHALL NOT appear in any list before it is used.

#### Scenario: Two questions in a row
- **WHEN** the owner asks a new question and then another new one
- **THEN** each has a conversation of its own, and neither has anything of the other

#### Scenario: Something changed meanwhile
- **WHEN** settings, packages or instructions changed after the spare was started
- **THEN** the next question gets a session that has the change

#### Scenario: No room
- **WHEN** the Mac needs room for another chat
- **THEN** the spare goes before any chat of the owner

### Requirement: Research draws its answers as the assistant does
Research SHALL know the cards, the live views and the saved elements of the assistant that serve looking things up, and SHALL follow the owner's own rules about cards.

#### Scenario: Products
- **WHEN** the owner asks which product to buy
- **THEN** the answer shows them with the element made for it, with photos

#### Scenario: He teaches the assistant a rule about cards
- **WHEN** the assistant adds a rule after the owner's yes
- **THEN** the next answer in Research follows it too

#### Scenario: A plain fact
- **WHEN** the answer is a single plain fact
- **THEN** it stays plain text

### Requirement: The room of list and answer can be changed
On a window with room for both, a handle SHALL change the width of the list and hide it. A button SHALL do the same. The width SHALL be remembered.

#### Scenario: The answer alone
- **WHEN** the owner drags the handle to the edge
- **THEN** the list is gone, and the button brings it back at its last width

#### Scenario: Sources
- **WHEN** the answer stands alone and the owner taps a source
- **THEN** the sources open beside it
