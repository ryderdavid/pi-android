## MODIFIED Requirements

### Requirement: Progress report card
With Idea mode on or off, the prompt SHALL teach a single progress report surface that shows the state of each part of the work and one suggested next step with a Proceed button, and SHALL ask for it when the owner asks where the work stands.

#### Scenario: Work remains
- **WHEN** the owner asks for a progress report and there is a next step the agent can take
- **THEN** the answer has one surface with the steps, the suggested next step and a Proceed button

#### Scenario: Proceed
- **WHEN** the owner taps Proceed
- **THEN** the agent receives `progress.proceed` with the suggested step and starts it, and sending, spending, scheduling or deleting still asks for its own confirmation

#### Scenario: Nothing left
- **WHEN** the owner asks for a progress report and the work is finished, or the agent has just finished the last of it
- **THEN** the surface shows the steps without a suggestion or a Proceed button, and in a session that has `archive_chat` it ends with an "Archive chat" button

#### Scenario: Archive chat
- **WHEN** the owner taps "Archive chat"
- **THEN** the phone leaves the chat at once with the same countdown and Undo as Archive in the chat menu, without another question and without a message to the agent

#### Scenario: Session on the phone
- **WHEN** the work is finished in a session without `archive_chat`
- **THEN** no archive button is offered

#### Scenario: Waiting on the owner
- **WHEN** the work cannot continue without the owner
- **THEN** the surface says what is needed and has no Proceed button

#### Scenario: Unrelated quick question
- **WHEN** the owner asks a quick question that is not about the progress of the work
- **THEN** the answer stays plain text
