# assistant-elements Specification

## Purpose

Native cards that the assistant defines, shows and improves by himself without a new app: what they may be made of, their limits, versions and links, and how the owner's taste shapes them.

## Requirements

### Requirement: Elements without a release
The assistant SHALL be able to define a native card from the building blocks of the installed app, show it in the same chat, and use it again later, without a new version of the app.

#### Scenario: No build and no restart
- **WHEN** an element is made, changed or undone while the assistant runs
- **THEN** the next card uses it, with the same app and without a restart

#### Scenario: First use
- **WHEN** the assistant defines an element that passes the checks and shows it with data
- **THEN** the card is drawn natively in the chat and the element is in the collection

#### Scenario: A week
- **WHEN** the assistant shows WeekAgenda with seven days of which two were not read
- **THEN** the next event stands on top, a tap on a day shows only that day, a tap on an event opens it, and the two days are marked as not read and never as free

#### Scenario: An app without a block
- **WHEN** an element uses a known block that the installed app has not named
- **THEN** the card is made with that block's stand-in, and the assistant is told so

#### Scenario: A busy week
- **WHEN** a finished card would be larger than the installed app can draw
- **THEN** it is written more densely, and content that is left out is said to be left out

#### Scenario: A missing block
- **WHEN** a definition uses a block that nobody knows
- **THEN** nothing is stored and the answer names the missing block

### Requirement: A definition is data within limits
A definition MUST NOT run code, reach the network or read anything but the data of its card. Its size, depth and repetition MUST be limited. The extension MUST enforce this, and so MUST an app that has the element blocks.

#### Scenario: Refused definitions
- **WHEN** a definition contains a script, an address, an agent function, a built-in name, a field for a secret, a built-in approval card or more parts than allowed
- **THEN** the extension does not store it, and an app with the element blocks does not draw it if it arrives anyway

#### Scenario: Words from outside
- **WHEN** a text in a definition stands word for word in a result of a mail or web tool
- **THEN** the definition is refused with the advice to put it into the data

### Requirement: Elements give no permission
An action of an element SHALL reach the assistant as a message and MUST NOT count as an approval, a payment, a login or a sent message.

#### Scenario: A button that sounds like consent
- **WHEN** an element's button is tapped and the assistant then wants to send something
- **THEN** the owner is asked in the same way as without the element

### Requirement: Readable when it fails
A card that cannot be drawn SHALL show its title and its data as plain rows and MUST NOT leave a gap or stop the chat.

#### Scenario: Broken element
- **WHEN** the extension cannot finish a card, or an app with the element blocks gets a broken one
- **THEN** its data is readable in its place and the rest of the chat works

### Requirement: Versions
Every change SHALL make a new version that can be undone. A card in the chat MUST keep the version it was made with.

#### Scenario: Smaller days
- **WHEN** the owner asks for smaller days
- **THEN** a new version is shown in the reply and the earlier card looks as before

#### Scenario: Undo
- **WHEN** the owner undoes the change in words or on the phone
- **THEN** the next card uses the earlier version, and both versions can still be read

### Requirement: The owner's style
What the owner says about cards in general SHALL be kept as short lines with his words, which he can read, correct, remove and undo. Nothing MUST be learned from taps alone.

#### Scenario: A line without his words
- **WHEN** the assistant wants to keep a line and quotes something the owner did not write
- **THEN** the line is refused

#### Scenario: Applied
- **WHEN** a new element is made after a line was kept
- **THEN** the assistant was given that line before it could define the element

### Requirement: The assistant can look first
With an app that has the element blocks, the assistant SHALL be able to get a picture of an element with its sample data, drawn by that app, before showing it. Without a picture the tool MUST NOT say that the look was checked.

#### Scenario: No phone
- **WHEN** the assistant's chat is not open on the phone, or the app cannot send a picture
- **THEN** the tool says that there is no picture and gives only the checks that need none

### Requirement: Usable by everyone, on every screen
Everything that can be tapped in an element SHALL be at least 48 dp in each direction and have a label for the screen reader. Elements MUST follow the theme, the text size and both widths of a folding phone.

#### Scenario: Large text on the narrow screen
- **WHEN** WeekAgenda is drawn at the largest text size on the narrow screen
- **THEN** no word is cut without an ellipsis and every day can be tapped

### Requirement: An element can open a web page
A part of an element SHALL be able to open a web page on a tap. The tap MUST NOT send anything to the assistant, change the card or count as an approval. The host MUST be visible.

#### Scenario: Three products
- **WHEN** the owner taps one of three products
- **THEN** the page of that product opens, and Back returns to the same place in the chat

#### Scenario: An app without the block
- **WHEN** the installed app has not named the block
- **THEN** the card shows the same content without a link

### Requirement: Addresses come from the data
An address MUST be https with a plain host name, and MUST come from the data of the card.

#### Scenario: Refused
- **WHEN** a definition holds an address, or a card holds one that is not https
- **THEN** it is refused with the reason

#### Scenario: No address
- **WHEN** the data of a product has no address
- **THEN** the product is shown without a link

#### Scenario: An address that carries more
- **WHEN** an address has a query that no web tool returned
- **THEN** the owner sees the full address and is asked before it opens
