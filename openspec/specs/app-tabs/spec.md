# app-tabs Specification

## Purpose

One bar for the whole app, so that nothing has to be looked for inside something else.

## Requirements

### Requirement: One bar for the whole app
With an assistant, the app SHALL show Agents, Artifacts, Feed and Coding at the bottom of every page, and SHALL keep the place in each. The keyboard and what fills the screen by itself MAY cover the bar.

#### Scenario: Change and come back
- **WHEN** the owner reads a coding chat, opens Feed and then Coding
- **THEN** he is in the same chat

#### Scenario: Tapped again
- **WHEN** the owner taps the tab that is open
- **THEN** it goes to its beginning: the assistant's chat, or the list of chats

#### Scenario: No assistant
- **WHEN** the app has no assistant
- **THEN** there is no bar, and Sessions opens as a panel over the chat

### Requirement: Agents opens on the assistant's chat
Agents SHALL open on the assistant's chat, with a way to his team at the top right.

#### Scenario: The team
- **WHEN** the owner opens the team and taps Agents
- **THEN** he is in the assistant's chat

### Requirement: Coding opens on the list
Coding SHALL open on the list of chats after the app starts, and a chat SHALL have a way back to the list. Where there is room for both, the list and the chat SHALL stand beside each other.

#### Scenario: Back
- **WHEN** the owner goes back from a chat
- **THEN** the list is there, and the app stays open

#### Scenario: From a notice
- **WHEN** the owner taps a notice of a coding chat
- **THEN** that chat is open, in Coding

#### Scenario: Out of reach
- **WHEN** the app starts while the Mac cannot be reached, and the owner writes to the assistant
- **THEN** the bar is there, the page says that the Mac cannot be reached, and the message is sent once it can

### Requirement: Coding has one floating header
Sessions and Changes SHALL share one floating pill that holds their switch and their filters, with search beside it. No row of filters SHALL stand below it.

#### Scenario: A project is chosen
- **WHEN** the owner chooses a project in the drop-down Project
- **THEN** its name stands in the pill, and both Sessions and Changes show only that project until he chooses All projects

#### Scenario: Both filters of Changes fit
- **WHEN** Changes is shown and the pill has room for Project and Status
- **THEN** they stand side by side, and Status shows how many changes need the owner

#### Scenario: They do not fit
- **WHEN** the screen is too narrow or the text too large for both
- **THEN** they are one menu, Filter, which stays open while status and project are chosen
- **AND** no choice changes whether they are one menu or two

#### Scenario: Sessions are searched
- **WHEN** the search of Sessions is open
- **THEN** Project stands at the end of the search field and keeps its choice
