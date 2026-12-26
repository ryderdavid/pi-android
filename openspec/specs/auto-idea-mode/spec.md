# auto-idea-mode Specification

## Purpose

Mac sessions choose the Idea mode guidance for each run: an active goal or a request to carry out work gets the compact coding set, and thinking, choosing or designing gets the full guidance. The owner can pin the mode with the bulb.

## Requirements

### Requirement: Goal runs use the coding set
While a goal is active, an unpinned conversation SHALL run with Idea mode off, without calling a decision model.

#### Scenario: Goal starts in a full conversation
- **WHEN** a goal is active and a run starts in an unpinned conversation with Idea mode on
- **THEN** the run uses the coding set, the `idea` status is `off`, and no decision request is sent

### Requirement: Owner messages choose the mode
For a run started by an owner message in an unpinned conversation, the host SHALL ask the configured decision model for one of `full`, `coding` or `plain` and apply it to that same run.

#### Scenario: Design question in a project
- **WHEN** the mode is off and the message is labelled `full`
- **THEN** that run has the full guidance and the status becomes `on`

#### Scenario: Work request
- **WHEN** the mode is on and the message is labelled `coding`
- **THEN** that run has the coding set and the status becomes `off`

#### Scenario: Quick question
- **WHEN** the message is labelled `plain`
- **THEN** the mode does not change

#### Scenario: Run started by an extension
- **WHEN** an extension message starts a run and no goal is active
- **THEN** the mode does not change and no decision request is sent

### Requirement: Failure keeps the current mode
The host SHALL keep the current mode when the decision fails, is unsure, or takes longer than 0.8 seconds.

#### Scenario: Slow provider
- **WHEN** the decision model does not answer within 0.8 seconds
- **THEN** the run starts with the current mode and no error is shown

### Requirement: The owner's choice pins the mode
`/idea on` and `/idea off` SHALL hold the mode for the conversation until `/idea auto`, including after reopening it.

#### Scenario: Pinned
- **WHEN** the owner sets the mode and then sends a message or starts a goal
- **THEN** the mode does not change and no decision request is sent

#### Scenario: Released
- **WHEN** the owner sends `/idea auto`
- **THEN** the next owner message is classified again

#### Scenario: Moved conversation
- **WHEN** an unpinned Scratch conversation is moved into a project
- **THEN** the copy keeps its mode and stays unpinned

### Requirement: Coding set
With Idea mode off, the prompt SHALL teach the core `pi-ui` blocks plus the `PlanReview` and `Confirm` surfaces, and SHALL ask for drawing only at the end of a run or when blocked on the owner.

#### Scenario: Project default
- **WHEN** a run starts with Idea mode off
- **THEN** the `idea_mode` section contains both surfaces and does not contain the full surface catalog

### Requirement: The classifier can be switched off
The daemon SHALL accept `ideaClassifier` as a `provider/model` id or `off`.

#### Scenario: Off
- **WHEN** `ideaClassifier` is `off`
- **THEN** no message is sent to a decision model, and goal runs still use the coding set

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

### Requirement: Yes or no questions come with a card
With Idea mode on or off, the prompt SHALL ask for a `choice` block with the options Yes and No whenever a final message asks the owner a question that yes or no answers, however short the message is.

#### Scenario: Short offer
- **WHEN** a one-sentence reply asks whether the agent should do something
- **THEN** it ends with a choice block whose title is the whole question and whose options are Yes and No

#### Scenario: Another card already asks
- **WHEN** the message has a Confirm, a plan review or a progress report with a button
- **THEN** no yes or no card is added

#### Scenario: Nothing to ask
- **WHEN** the reply has no question for the owner
- **THEN** no card is drawn and no question is added for its sake
