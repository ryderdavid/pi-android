## ADDED Requirements

### Requirement: Natural apostrophe spacing in Plex chat text
The existing Sans preference SHALL use standard IBM Plex Sans in the UI and chat with system fallback for Chinese. Chat prose SHALL render English contractions with proportional apostrophe spacing without changing the underlying text.

#### Scenario: A contraction streams into the reply
- **WHEN** “I’” is followed by “ll check” in a later update
- **THEN** “I’ll” reads as one word during and after streaming, and copying retains U+2019

#### Scenario: Mixed punctuation
- **WHEN** a reply contains “don’t”, a straight apostrophe, Chinese quotations and inline code
- **THEN** the contraction has no word-sized gap and Chinese text remains readable, punctuation retains its Unicode values and code retains its monospace font

### Requirement: Complete glyphs in compact chat and session text
The chat header, composer, chips and slim session rows SHALL display single-line text without vertically cropping accents or descenders across supported fonts and text sizes.

#### Scenario: Title and one-line draft
- **WHEN** the title contains “Session archiving” and the owner types “one more thing.” on one line
- **THEN** both g tails are fully visible, the caret remains visible and long titles still ellipsize horizontally

#### Scenario: Larger text and fallback fonts
- **WHEN** a chip or slim session row displays “Égjpqy 中文” at an enlarged text scale
- **THEN** the glyphs fit vertically without overlapping adjacent lines or controls

### Requirement: Manual project archiving in the Sessions drawer
The owner SHALL be able to archive and unarchive any non-Scratch, non-current project folder from the Sessions drawer via a long-press action sheet on the folder header. Archiving a project SHALL NOT delete or modify session files on disk or in the daemon.

#### Scenario: Archive a project from its header
- **WHEN** the owner long-presses an inactive, non-Scratch project header and taps `Archive project`
- **THEN** the project disappears from the default drawer list, an Undo snackbar is shown, and the project appears inside the bottom `Archived` section

#### Scenario: Guardrails for Scratch and current project
- **WHEN** the owner long-presses the `Scratch` header or the currently active project's header
- **THEN** `Archive project` is not offered (or is disabled with an explanation) so active work and Scratch cannot be hidden accidentally

#### Scenario: Undo or unarchive restores the project
- **WHEN** the owner taps `Undo` after archiving or taps `Unarchive` inside the `Archived` sheet
- **THEN** the project and its non-individually-archived sessions return to the default drawer list

### Requirement: Manual archiving of individual sessions
The owner SHALL be able to archive and unarchive individual sessions from the session action sheet (`…` / long-press on a session card). Deleting a session SHALL also remove its archived entry.

#### Scenario: Archive a single session
- **WHEN** the owner opens the action sheet on an inactive session and taps `Archive`
- **THEN** the session is hidden from the default drawer list, an Undo snackbar is shown, and the session appears in the `Archived` sheet

#### Scenario: Delete cleans up archive state
- **WHEN** the owner deletes a session that is marked archived
- **THEN** its key is removed from the archived session store

### Requirement: Configurable auto-archive for old sessions with safety exemptions
The app SHALL provide an **Auto-archive old sessions** setting (`Off`, `7`, `14`, `30`, `90` days; default `Off`) and a **Keep named sessions visible** toggle (default `On`) under **Settings → Chat & Appearance → Messages**. Auto-archiving SHALL be evaluated dynamically from session activity age without moving or mutating session files.

#### Scenario: Old unnamed sessions slip into Archived
- **WHEN** auto-archive is set to `30 days`, `Keep named sessions visible` is on, and an inactive, unpinned, unnamed session has not had activity for more than 30 days
- **THEN** it is hidden from the default drawer list and appears under `Archived` labeled `Auto > 30d`

#### Scenario: Exemptions keep important sessions visible
- **WHEN** a session older than the auto-archive cutoff is currently open, actively running on Studio, pinned, or named (while `Keep named sessions visible` is on)
- **THEN** it remains visible in the default drawer list

#### Scenario: Disabling auto-archive restores sessions immediately
- **WHEN** the owner changes auto-archive from `30 days` back to `Off`
- **THEN** every session that was only auto-archived immediately reappears in the default drawer list

#### Scenario: Fully archived non-current folders roll up
- **WHEN** every session in a non-current, non-Scratch project is archived (manually or by age)
- **THEN** the project header is omitted from the default drawer list and grouped under `Archived`

### Requirement: Archived items remain retrievable and searchable
Archived projects and sessions SHALL be hidden by default in the Sessions drawer, browsable via one compact **Archived** entry at the bottom of the drawer (omitted when zero items are archived), and always included in search results with a clear visual badge.

#### Scenario: Empty archive leaves zero clutter
- **WHEN** no projects or sessions are archived (manually or by auto-archive)
- **THEN** no `Archived` row is rendered in the Sessions drawer

#### Scenario: Search surfaces archived sessions with a badge
- **WHEN** the owner types a query in the Sessions drawer search dock that matches an archived session
- **THEN** the session appears in the search results with a muted `Archived` pill, can be tapped to open, and offers `Unarchive` in its long-press sheet

#### Scenario: Opening an archived session keeps it visible while active
- **WHEN** the owner opens an archived session from search or the `Archived` sheet
- **THEN** the session opens normally in its own workspace and remains visible while it is the active session

### Requirement: Flat Recent chats view with project chips
The Sessions drawer SHALL provide a **Recent / By project** toggle that switches between the existing collapsible project folders and a flat list of active sessions sorted by most recent activity. The selected view mode SHALL persist across app restarts.

#### Scenario: Switch to Recent chats view
- **WHEN** the owner selects the `Recent` view in the Sessions drawer
- **THEN** active sessions from all projects (respecting `Current` and `Named` filters) appear in one flat list sorted newest-first without project folder headers, and each row shows its project name in a chip

#### Scenario: Pinned and Archived stay separated
- **WHEN** the drawer is in `Recent` view with pinned and archived sessions
- **THEN** pinned sessions remain in the top `Pinned` section and archived sessions remain hidden behind the bottom `Archived` row

### Requirement: Slim 2-line grouped session rows
Session rows across **Recent**, **By project**, **Pinned**, **Search**, and **Archived** views SHALL use a compact 2-line layout inside a hairline-divided grouped card container with no left vertical accent bar on individual rows.

#### Scenario: Slim row anatomy in flat vs grouped views
- **WHEN** a session row is rendered in `Recent`, `Pinned`, `Search`, or `Archived`
- **THEN** line 1 displays the optional active dot, single-line title, subtle pin/named markers, and tabular relative age; line 2 displays the project chip, optional `Replying`/`Active`/`Archived`/fork chips, and compact message count; and a trailing `…` (or `×` for Pinned) button provides quick actions

#### Scenario: No redundant project chip inside project folders
- **WHEN** a session row is rendered under its own project header in `By project` view
- **THEN** line 2 omits the project chip while keeping the same compact 2-line height and hairline-divided grouped card styling

### Requirement: Pin and unpin from the chat detail menu
The chat detail menu (`ChatCommandCenterSheet`) SHALL allow the owner to pin or unpin the currently open session directly inside the chat, synchronized with the Sessions drawer's **Pinned** section and persisted across app restarts.

#### Scenario: Pin the open chat
- **WHEN** the owner opens the chat detail menu on an unpinned saved session and taps `Pin to top`
- **THEN** the session is saved to `PinnedSessionsStore` and immediately appears in the `Pinned` section when opening the Sessions drawer

#### Scenario: Unpin from the open chat
- **WHEN** the owner opens the chat detail menu on a pinned session and taps `Unpin`
- **THEN** the session is removed from `PinnedSessionsStore` and disappears from the `Pinned` section

#### Scenario: Key matches across local and Studio sessions
- **WHEN** a session is pinned from the chat detail menu on either a local engine or Mac Studio
- **THEN** its stored key matches the exact `summary.file.absolutePath` key used by the Sessions drawer so the pin indicator and `Pinned` section stay in sync
