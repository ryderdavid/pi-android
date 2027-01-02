# feed Specification

## Purpose

The feed of ideas, updates and news that the assistant fills from the owner's interests: where it stands, what is in it, and what can be done with an item.

## Requirements

### Requirement: The feed has its own view
With a Mac connected that has an assistant, the app's bar SHALL offer Feed. Sessions SHALL NOT contain the feed or its items.

#### Scenario: Something new
- **WHEN** items arrived since the owner last opened the feed
- **THEN** the tab carries a dot on every page until he opens it

#### Scenario: No assistant
- **WHEN** no Mac with an assistant is connected
- **THEN** Feed is not offered

#### Scenario: A release in the feed
- **WHEN** the owner opens the chat that a release belongs to, and then goes back
- **THEN** he is in the feed again

### Requirement: A stream of ideas, updates and news
The feed SHALL show open and saved items newest first, with the filters All, For you, News and Saved. Each item SHALL say where it comes from and, when known, why it is there.

#### Scenario: Filter
- **WHEN** the owner chooses News
- **THEN** only reading is shown

### Requirement: Items can be acted on
An idea SHALL be startable, news SHALL be openable and discussable, and every item SHALL be dismissable with an undo.

#### Scenario: Start an idea
- **WHEN** the owner taps Start on an idea
- **THEN** the assistant gets one message about it, and the item shows that it is being worked on

#### Scenario: Dismissed
- **WHEN** the owner dismisses an item
- **THEN** it leaves the stream, and the same thing is not added again

### Requirement: Filled from his interests
The feed SHALL be filled during the day from the interests that are on, with at most five new items each time and twenty a day. It SHALL NOT be filled before the owner has confirmed his interests.

#### Scenario: The address
- **WHEN** the model chooses an item
- **THEN** its link is the one of the search result it chose

#### Scenario: Failure
- **WHEN** a fill fails
- **THEN** what was there stays, and the page says that the last fill did not work

### Requirement: He decides what it follows
The owner SHALL be able to switch each interest and each source on or off, add an interest, edit the brief, and turn the feed off.

#### Scenario: Interest off
- **WHEN** he switches an interest off
- **THEN** it is not searched for at the next fill

### Requirement: Updates do not repeat
An update from another package SHALL be one item for as long as it is open.

#### Scenario: Release checklist
- **WHEN** a release checklist is opened and later settled
- **THEN** one item appears and then leaves the feed

### Requirement: The filters stay
The filters of the feed SHALL stand under its title at the height of those in Sessions and SHALL stay there while the list scrolls.

#### Scenario: Far down
- **WHEN** the owner has scrolled down and taps News
- **THEN** he sees only news, from the top

### Requirement: When it was updated
The feed SHALL say under its title when it was updated, that it is looking, or what went wrong.

#### Scenario: The last update failed
- **WHEN** the last update did not work
- **THEN** the line under the title says so in the warning colour

### Requirement: The button says what he gets
An idea SHALL be able to carry the words of its button, at most 24 characters. Without them the button SHALL say "Start".

#### Scenario: A plot
- **WHEN** an idea came with "Plot it"
- **THEN** its button says "Plot it", and a tap starts the idea as before

### Requirement: A saved item has a filled bookmark
The bookmark of a saved item SHALL be filled in the accent colour, without a surface behind it. Otherwise it SHALL be an outline.

#### Scenario: Saved
- **WHEN** the owner taps the bookmark of an item
- **THEN** the bookmark is filled, and a second tap makes it an outline again
