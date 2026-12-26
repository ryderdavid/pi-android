# agent-model Specification

## Purpose

Which model the owner's agent thinks with: the one on the Mac, a cloud model for one reply, or a lasting choice, and how the app shows where messages go.

## Requirements

### Requirement: A cloud model for one reply
The system SHALL let the owner choose a cloud model in the message box, use it for the next message only, and return the agent to the model on the Mac when that reply has ended.

#### Scenario: One reply
- **WHEN** the owner chooses a cloud model and sends a message
- **THEN** the agent answers with that model, and is back on the Mac's model when the reply has ended, failed or was stopped

#### Scenario: Approval in between
- **WHEN** the reply waits for an approval
- **THEN** the cloud model stays until the reply has ended

#### Scenario: Changed his mind
- **WHEN** the owner chooses a cloud model and then "Back to this Mac" before sending
- **THEN** nothing is changed in Rakazo

#### Scenario: The daemon restarts
- **WHEN** the daemon stops during a cloud reply and starts again
- **THEN** the agent is returned to the Mac's model once the reply has ended

#### Scenario: The model is refused
- **WHEN** Rakazo does not accept the model
- **THEN** the message is not sent with another model, and the owner sees that it was not sent

### Requirement: A lasting choice
The agent's page SHALL let the owner set the model the agent always uses, and SHALL say that check-ins use it too and what leaves the Mac. The system SHALL keep a cloud model beyond one reply only when the owner asked for it, there or with "Stay in the cloud until I switch back" in the message box.

#### Scenario: Set on his page
- **WHEN** the owner opens "Thinks with" on the agent's page and chooses a cloud model
- **THEN** it is used for everything until he chooses another

#### Scenario: Not carried out
- **WHEN** the Mac or Rakazo does not carry it out
- **THEN** the setting stays as it was and says so

#### Scenario: No bar
- **WHEN** a cloud model is the lasting choice
- **THEN** the message box shows a cloud instead of the laptop and no line, and tapping the cloud offers the way back

### Requirement: The message box says where a message goes
The message box SHALL show a small mark for where the agent always thinks, a laptop for the Mac and a cloud for a cloud model, and SHALL name the cloud model in a line only while one is used for a single reply.

#### Scenario: On the Mac
- **WHEN** the agent uses the model on the Mac
- **THEN** the message box shows the mark, and tapping it opens the picker with the draft in view

#### Scenario: Chosen in Rakazo
- **WHEN** a cloud model was chosen in Rakazo itself
- **THEN** the message box shows the cloud, and the picker and his page name the model

#### Scenario: Not the Mac's model
- **WHEN** the account's main model is not the one on the Mac, or the daemon is older
- **THEN** no mark and no picker are shown

#### Scenario: He is working
- **WHEN** the picker is opened while he works
- **THEN** it says that a message joins the reply he is writing, and no cloud model can be chosen

#### Scenario: He starts to work before Send
- **WHEN** he starts something between the choice and Send, so that the message joins it
- **THEN** the message box says that the chosen model was not used

### Requirement: His page names the model
The agent's page SHALL show what he always thinks with. A cloud model for a single reply SHALL NOT change what the row says.

#### Scenario: Tap
- **WHEN** the owner taps the row
- **THEN** the lasting choice opens over the page
