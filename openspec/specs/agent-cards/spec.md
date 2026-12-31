# agent-cards Specification

## Purpose

Cards the owner's agent answers with for everyday matters: places, days, money, important mail, and what is still open.

## Requirements

### Requirement: Places on a map
The system SHALL show places from the agent as a numbered list with a map, and SHALL open a larger map on a tap.

#### Scenario: In the chat
- **WHEN** a Places card arrives
- **THEN** the pins have the numbers of the list, overlapping pins share a marker, and the map source is credited

#### Scenario: Opened
- **WHEN** the owner taps the map
- **THEN** a live map opens, choosing a pin shows that place, and a route opens in Google Maps

#### Scenario: No connection
- **WHEN** the map cannot be loaded
- **THEN** the list stays usable and the card offers to try again

#### Scenario: Unknown position
- **WHEN** a place has no coordinates
- **THEN** it is listed without a pin

### Requirement: Following something until it is done
The system SHALL provide cards for what others owe the owner, watches, deadlines and proof, and SHALL show what is unknown as plainly as what is known.

#### Scenario: Deadline
- **WHEN** a Deadline card is shown on a later day
- **THEN** the days left are counted from the phone's date, and letting it pass is as easy to choose as acting

#### Scenario: Several answers
- **WHEN** the owner answers one row of a Waiting card
- **THEN** that row shows the answer, also after a restart, and the others can still be answered

### Requirement: Days
The system SHALL provide cards for a day out, a trip and a family week.

#### Scenario: Early closing
- **WHEN** a stop closes before the planned visit ends
- **THEN** the card says so

#### Scenario: During a trip
- **WHEN** the trip is under way
- **THEN** the card opens on today

### Requirement: Money
The system SHALL add up a purchase on the phone and SHALL NOT let a card buy, send or accept anything.

#### Scenario: Optional extra
- **WHEN** the owner turns on an extra
- **THEN** the total changes at once and the agent receives the choice

### Requirement: Taught only to the agent
The system SHALL teach these cards to the agent and leave the instructions of coding chats unchanged.

#### Scenario: Little room
- **WHEN** the owner's own instructions leave little room
- **THEN** the general cards are left out first and the owner's text is never shortened

### Requirement: The agent asks yes or no with a card
The agent SHALL be taught to end a final reply that asks a yes or no question with a choice block of Yes and No, and SHALL be told that the answer is not permission for anything Rakazo must approve.

#### Scenario: A question
- **WHEN** the agent needs a yes or no answer to continue
- **THEN** its reply ends with the card, and the tap arrives as the owner's message

#### Scenario: Something to approve
- **WHEN** the next step sends, spends, books, changes or deletes something
- **THEN** the agent calls the tool and Rakazo asks the owner, without a card in its place

### Requirement: Important mail
The system SHALL provide a card for mail that needs the owner, which leads with what is asked of him, SHALL let him answer each mail by itself, and SHALL NOT send mail.

#### Scenario: Arrives
- **WHEN** the card arrives
- **THEN** each mail shows what to do, who asks and by when, the first is open with a quote from the mail, and how many were looked at is shown

#### Scenario: Next steps from the agent
- **WHEN** a mail is open
- **THEN** its buttons are the next steps the agent wrote for that mail, in his words and order, and the app adds none of its own

#### Scenario: A renewal
- **WHEN** the mail announces that a subscription renews
- **THEN** the agent offers outcomes such as letting it renew or cancelling it, and no reply

#### Scenario: Something to write
- **WHEN** the owner chooses a step that comes with a text
- **THEN** he can change the text in the card, and the agent gets it as it then is

#### Scenario: Something else
- **WHEN** none of the steps fits
- **THEN** the owner can say in his own words what to do with that mail

#### Scenario: No steps
- **WHEN** the agent wrote no steps for a mail
- **THEN** the card offers to ask him what can be done, and guesses nothing

#### Scenario: Several answers
- **WHEN** the owner decided one mail
- **THEN** that mail shows the chosen step in the agent's words, also after a restart, the next one opens, and the others can still be answered

#### Scenario: Left out
- **WHEN** the agent says what he left out
- **THEN** the owner can see the groups in the card, with the steps the agent offers for them

#### Scenario: Nothing important
- **WHEN** no mail needs the owner
- **THEN** the card shows only what was left out

### Requirement: Cards the Mac's model closed wrongly
The daemon SHALL make a card in the agent's reply drawable when only closing brackets, its last line or the actions of the mail card are wrong or missing, and SHALL leave every other text unchanged.

#### Scenario: Wrong order
- **WHEN** a card ends with its closing brackets in the wrong order
- **THEN** the phone receives it with the same content and is able to draw it

#### Scenario: Sound
- **WHEN** a card can be read as it is
- **THEN** it is passed on unchanged

### Requirement: Buttons to places
Buttons in the assistant's cards SHALL be able to lead to a place, given as session ID and kind, without sending or approving anything.

#### Scenario: Checklist
- **WHEN** such a button names a checklist
- **THEN** its chat opens there

#### Scenario: Unknown
- **WHEN** ID or kind match nothing
- **THEN** the app says that the place is gone

### Requirement: Cards that load and save in the assistant's chat
Cards on the assistant's own screen SHALL load and save their data on the Mac without a turn of the assistant.

#### Scenario: Open a space
- **WHEN** the owner opens a space in the assistant's chat
- **THEN** its page opens with the present data, and what he ticks is saved on the Mac without a message

#### Scenario: Pictures
- **WHEN** a card shows a picture that his own picture search found
- **THEN** it loads by itself, and a picture whose address came from a mail waits for a tap

#### Scenario: Refused
- **WHEN** a package refuses a change
- **THEN** the card says why, and the change is not sent again

#### Scenario: The Mac is away
- **WHEN** the assistant's process cannot be reached
- **THEN** the change is kept on the phone and saved when it is back

#### Scenario: Older Mac
- **WHEN** the daemon does not know such calls
- **THEN** the card says that the Mac needs an update

### Requirement: The checklist says what closes
While not everything on a release checklist is marked as working, it SHALL say above its button how many tasks close and what stays open.

#### Scenario: One fails
- **WHEN** three of four items work and one does not
- **THEN** it says "Closes 3 tasks. The spec stays open until everything works."

#### Scenario: All work
- **WHEN** everything is marked as working
- **THEN** it says what else happens then, in the words of the sender
