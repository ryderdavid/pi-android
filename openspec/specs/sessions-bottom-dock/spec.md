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
In the list view the top bar SHALL have, from left to right, the overflow menu, search, view and new session, the last being the chat header's own control. New session SHALL request exactly one session and return to the chat.

#### Scenario: Search
- **WHEN** the owner taps search
- **THEN** the top bar becomes the search field with the keyboard open, and back returns to the list without closing the drawer

#### Scenario: Tree
- **WHEN** the owner switches to Tree
- **THEN** the list's search, view and new session controls are not shown

### Requirement: View menu
The view control SHALL offer Recent or By project, This project only and Named only, and with By project the order of projects and of the chats within them. Filters that are on SHALL be visible above the list and removable there.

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
