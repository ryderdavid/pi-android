# sessions-bottom-dock Specification

## Purpose
Give Sessions list users one reachable place to search history and start a session without obstructing results or changing the Tree view.

## Requirements

### Requirement: Persistent list-only controls
Sessions list mode SHALL expose exactly one search field and one new-session action in a fixed bottom row, with the filter row (filter pills and the session count) directly above it. The search field SHALL occupy the available space before the trailing plus. None of these controls SHALL scroll with the list or cover session content, and none SHALL remain at the top of the drawer.

#### Scenario: Browse a long history
- **WHEN** the user scrolls from the first to the last session
- **THEN** the filter row, search and plus stay at the bottom, the last row can be fully revealed and tapped, and there is no top search field, top filter row, header plus or full-width New chat button.

#### Scenario: Filters above search
- **WHEN** the owner taps a filter pill
- **THEN** it is in the row directly above the search field, the filter applies as before, and the count beside the pills updates

#### Scenario: Empty and transitional states
- **WHEN** the list is loading, has no sessions, shows no matches, or reports an error
- **THEN** the dock remains present, the empty illustration has no second create action, and applicable retry, clear-search and filter recovery actions remain available.

#### Scenario: Switch views
- **WHEN** the user switches to Tree and back
- **THEN** Tree retains its own locate, search and menu controls with no list dock or reserved dock space, and returning restores one list dock with the existing list query.

### Requirement: Preserve native controls and session behavior
The dock SHALL reuse the existing native Sessions search field and the chat header's circular accent plus control, including its theme-dependent material, icon and press feedback. The drawer MUST use the existing new-session flow and MUST NOT change the main chat header's visibility rules.

#### Scenario: Start a chat
- **WHEN** the user taps the dock plus with or without an active search
- **THEN** a single tap requests one new session on the current target, dismisses the keyboard and returns to chat through the existing navigation path without duplicate navigation or haptics.

#### Scenario: Appearance and accessibility
- **WHEN** the controls are inspected in both themes and in English and Chinese
- **THEN** the plus matches the chat header control, exposes a localized New session button with a minimum 48 dp touch target, and remains distinguishable from the field's Clear action.

### Requirement: Search and navigation continuity
Moving search SHALL preserve the current query pipeline, editing and composition, indexing feedback, errors, clear behavior and accessibility. Existing filters, result counts, grouping, row actions, overflow menu and return gestures SHALL remain functional.

#### Scenario: Type and clear
- **WHEN** a user enters a query using a composing keyboard while indexing updates arrive and then taps Clear
- **THEN** intermediate composition is not reset by result updates, results track the query, and clearing restores the prior unsearched view under the same filters.

#### Scenario: Filter and navigate
- **WHEN** the user filters or sorts, opens or long-presses a row, uses More, or swipes back
- **THEN** the usual count, row action, menu or return behavior occurs and editing gestures in the search field do not accidentally close the drawer.

### Requirement: Adaptive layout and keyboard safety
The dock SHALL remain inside the usable drawer width above system navigation and the visible keyboard, without duplicate bottom insets. The field and plus SHALL remain usable during resizing and large text settings.

#### Scenario: Open and dismiss the keyboard
- **WHEN** the keyboard opens and closes with gesture or three-button navigation
- **THEN** both controls remain reachable without an extra bottom gap, the results viewport resizes, and dismissing the keyboard does not erase the query.

#### Scenario: Fold or change width
- **WHEN** a populated query is visible as the device folds, unfolds or enters a narrow split window
- **THEN** query and filters survive, no duplicate dock appears, and both controls fit the actual pane rather than the full display.

#### Scenario: Limited space
- **WHEN** larger fonts, indexing feedback or supporting error text increase layout pressure
- **THEN** the input remains editable, clear and plus remain distinct usable targets, feedback stays accessible and the plus remains aligned with the input rather than the supporting text.
