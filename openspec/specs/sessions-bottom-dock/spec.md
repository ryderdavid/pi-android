# sessions-bottom-dock Specification

## Purpose
Give Sessions list users one reachable place to search history and start a session without obstructing results or changing the Tree view.

## Requirements

### Requirement: Search and navigation continuity
Moving search SHALL preserve the current query pipeline, editing and composition, indexing feedback, errors, clear behavior and accessibility. Existing filters, result counts, grouping, row actions, overflow menu and return gestures SHALL remain functional.

#### Scenario: Type and clear
- **WHEN** a user enters a query using a composing keyboard while indexing updates arrive and then taps Clear
- **THEN** intermediate composition is not reset by result updates, results track the query, and clearing restores the prior unsearched view under the same filters.

#### Scenario: Filter and navigate
- **WHEN** the user filters or sorts, opens or long-presses a row, uses More, or swipes back
- **THEN** the usual count, row action, menu or return behavior occurs and editing gestures in the search field do not accidentally close the drawer.

### Requirement: List controls in the top bar
In the list view the top bar SHALL have search as its only control. While searching, the bar SHALL be the search field, with the view menu beside it. Tree SHALL be reached from the menu of the open chat, and pulling the list down SHALL read it again.

#### Scenario: Search
- **WHEN** the owner taps search
- **THEN** the top bar becomes the search field with the keyboard open, and back returns to the list without closing the drawer

#### Scenario: Tree
- **WHEN** the owner switches to Tree
- **THEN** the list's search, view and new session controls are not shown

### Requirement: View menu
The view control SHALL offer by activity or By project, Named only, the paths of the files and importing a chat, and with By project the order of projects and of the chats within them. Named only SHALL be visible above the list and removable there.

#### Scenario: Filter
- **WHEN** the owner turns on Named only and closes the menu
- **THEN** a chip and the count are above the list, and tapping the chip shows all chats again

### Requirement: The start bar defaults to Scratch
On the Mac, the start bar SHALL name Scratch unless the owner picked a project in it or filtered the list to one. After a chat was started the choice made in the bar SHALL be forgotten.

#### Scenario: A project's chat is open
- **WHEN** a chat of a project is open and the owner starts a chat from the unfiltered list
- **THEN** it starts in Scratch

#### Scenario: Filtered
- **WHEN** the list shows only one project
- **THEN** the bar names that project

### Requirement: The list goes by what is happening
Unless the owner chose By project, the list SHALL show in this order the chats that need him, pinned ones, those at work, and the others by their last change. Each row SHALL name its project and say what is going on where that is known. Chats untouched for a week SHALL be behind one line at the end.

#### Scenario: One project
- **WHEN** the owner taps a project above the list
- **THEN** only its chats are shown, older ones too, and a new chat starts there

### Requirement: A new chat starts from the list
The list SHALL have an entry field at the bottom that names the project a new chat starts in and lets the owner choose another. Sending SHALL open one new chat with that message. Beside an open chat a round button SHALL stand in its place.

#### Scenario: Say it
- **WHEN** the owner writes into the field and sends
- **THEN** a new chat in that project is open with his message, and no other chat got it
