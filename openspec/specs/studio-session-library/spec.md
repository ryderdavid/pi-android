# studio-session-library Specification

## Purpose
Let the owner see and reopen Mac Studio sessions from every project in one Sessions drawer, while each conversation always runs in its own project's workspace.

## Requirements

### Requirement: All Studio projects are listed
When connected to a Mac Studio, the Sessions list SHALL include sessions from every project folder on the Mac, not only the current workspace. Starting or switching to a session in one project MUST NOT remove other projects' sessions from the list.

#### Scenario: Second project
- **WHEN** the owner has sessions in `pi-android`, starts a new session in `thought-catalog`, and opens the drawer
- **THEN** both `pi-android` and `thought-catalog` appear as groups with their sessions

#### Scenario: Chat sessions
- **WHEN** the owner also has Chat (Knowledge) sessions
- **THEN** they remain listed in their own group, as they are today

#### Scenario: Count
- **WHEN** the list header shows the session count
- **THEN** it counts sessions across all listed groups, consistent with the active filters

### Requirement: Collapsible project groups
Sessions SHALL be grouped by project folder. The current project's group SHALL be first and marked Current; other groups SHALL follow in order of most recent activity. Each group SHALL be collapsible, and collapse state SHALL persist while the app process lives.

#### Scenario: Collapse and reopen
- **WHEN** the owner collapses `thought-catalog`, closes the drawer and reopens it
- **THEN** `thought-catalog` is still collapsed and the other groups are unchanged

#### Scenario: Current filter
- **WHEN** more than one project is listed and the owner selects the Current project filter
- **THEN** only the current project's group is shown, and clearing the filter restores all groups

#### Scenario: Search across projects
- **WHEN** the owner searches
- **THEN** matching sessions from every project are shown under their project groups

### Requirement: Open a session in its own workspace
Opening a session SHALL attach the phone to a Mac process running that conversation, in that conversation's own workspace. A session MUST NOT be opened inside an engine running in a different workspace.

#### Scenario: Open from another project
- **WHEN** the current workspace is `pi-android` and the owner taps a `thought-catalog` session
- **THEN** the app switches to the `thought-catalog` workspace, opens that session, shows its transcript, and the header shows `thought-catalog`

#### Scenario: Same project
- **WHEN** the owner taps another session in the current project
- **THEN** it opens with the existing in-place switch, without reconnecting

#### Scenario: Switch fails
- **WHEN** the workspace switch or the session open fails
- **THEN** the owner sees an error, stays in a working session, and the list remains intact

### Requirement: Switching never interrupts a conversation
Switching SHALL only change which conversation the phone shows. A conversation that is already live in a Mac process SHALL be reattached, not reloaded. A conversation that is not live SHALL be opened in a fresh process. A process holding one conversation MUST NOT be made to load another. Switching MUST NOT be refused because a turn is running.

#### Scenario: Switch away mid-reply
- **WHEN** Pi is replying in session A and the owner opens session B in another project
- **THEN** B opens without a refusal or busy notice, and A's turn keeps running on the Mac to completion

#### Scenario: Come back
- **WHEN** the owner later opens session A again
- **THEN** the phone reattaches to A's process and shows the finished reply, or the reply still streaming, with nothing aborted or reloaded

#### Scenario: Same project, two conversations
- **WHEN** the owner opens a different session in the project whose process is running a turn in another conversation
- **THEN** a fresh process opens the chosen session, and the running turn is unaffected

#### Scenario: Idle session in place
- **WHEN** the owner opens a session in the current project while the current process is idle
- **THEN** the current process may switch to it in place, as a fast path

### Requirement: Live session listing
The daemon SHALL report, to authenticated clients, each live session process with its workspace, its current conversation file, and whether a turn is running.

#### Scenario: Listing
- **WHEN** two processes are live, one replying and one idle
- **THEN** the listing names both, with their conversation files, and marks only the first as running

#### Scenario: Conversation changes in a process
- **WHEN** a process starts a new conversation or switches to another file
- **THEN** the listing reflects the new file

### Requirement: Unavailable project folders
A group whose folder does not correspond to an available Studio workspace SHALL remain visible, SHALL be labeled unavailable, and its sessions SHALL NOT be opened from the drawer.

#### Scenario: Removed worktree
- **WHEN** a worktree with past sessions has been deleted from the Mac
- **THEN** its group shows as unavailable, tapping a session explains why it cannot be opened, and no workspace switch is attempted

### Requirement: Local mode unchanged
On-device (non-Studio) session listing, grouping and opening SHALL behave as before.

#### Scenario: Local engine
- **WHEN** the app runs a local engine with sessions in several folders
- **THEN** the drawer lists and opens them exactly as it did before this change

### Requirement: The Mac owns the archive and pin record
For Mac Studio chats, the system SHALL store archived chats, archived projects, pinned chats and the auto-archive policy on the Mac, and the phone SHALL display that record. Chat files SHALL NOT be moved or edited.

#### Scenario: Reinstalled app
- **WHEN** the owner reinstalls the app and connects to the Mac
- **THEN** the same chats and projects are archived and pinned as before

#### Scenario: Several writers
- **WHEN** two processes change the record at the same time
- **THEN** both changes are kept

#### Scenario: Damaged record
- **WHEN** the record cannot be read
- **THEN** it is left in place and the problem is reported, and no change overwrites it

### Requirement: Offline archive and pin changes
The phone SHALL show the last known record while the Mac is unreachable and SHALL apply changes made offline once it reconnects.

#### Scenario: Archive while offline
- **WHEN** the owner archives a chat with no connection and later reconnects
- **THEN** the chat is hidden at once and the Mac records it after reconnecting, exactly once

### Requirement: Existing phone records move to the Mac
The phone SHALL copy its existing archives, pins and policy to the Mac once, and SHALL keep its own copy until the Mac confirms.

#### Scenario: Connection lost during the copy
- **WHEN** the connection drops before the Mac confirms
- **THEN** the copy is retried later and no entry is lost or duplicated

### Requirement: Archive the open chat by asking
The agent SHALL be able to archive only its own current chat, and only after the owner approves a card.

#### Scenario: Approved
- **WHEN** the owner approves and the reply ends
- **THEN** the phone leaves the chat, shows Undo with a ten-second countdown, and the chat is then archived

#### Scenario: Declined or no app attached
- **WHEN** the owner declines, or no app is attached to ask
- **THEN** nothing is archived

#### Scenario: Phone disconnects during the countdown
- **WHEN** the phone loses its connection after the reply ends
- **THEN** the chat is still archived

### Requirement: Archive the open chat from its menu
The chat menu SHALL offer Archive for a saved chat that is not replying, with the same leave and Undo.

#### Scenario: Undo
- **WHEN** the owner taps Undo before the ten-second countdown ends
- **THEN** the chat is not archived and stays in the Sessions drawer

#### Scenario: Leaving fails
- **WHEN** a new chat cannot be opened
- **THEN** the owner stays in the chat, is told why, and the chat is not archived

#### Scenario: Countdown
- **WHEN** the drawer shows Undo for an archive
- **THEN** the bar shows the seconds left, and it closes when the archive takes effect

### Requirement: Archiving a chat wins over its pin
A chat the owner archives SHALL leave the drawer even when it is pinned. Pins SHALL still keep a chat visible when its project is archived or it is old enough to auto-archive.

#### Scenario: Archive a pinned chat
- **WHEN** the owner archives a pinned chat
- **THEN** it leaves the Pinned section and appears under Archived

#### Scenario: Pin an archived chat
- **WHEN** the owner pins an archived chat
- **THEN** it is no longer archived and appears in the Pinned section

### Requirement: Pin is a top action of the chat menu
The chat menu SHALL show Pin chat, or Unpin chat for a pinned chat, as a tile in its top grid, and SHALL list Export in Session & Policy.

#### Scenario: Pin from the top grid
- **WHEN** the owner opens the chat menu of a saved chat and taps Pin chat
- **THEN** the chat joins the Pinned section of the Sessions drawer and the tile reads Unpin chat the next time

### Requirement: Pinned card
The Sessions drawer SHALL show pinned chats in one foldable, full-width rounded card with its header inside, without a guide rail, an indent or a folder tile. The card SHALL be absent when no listed chat is pinned and while searching.

#### Scenario: Fold
- **WHEN** the owner taps the Pinned header
- **THEN** the chats fold away and the header remains as a rounded card with their number

### Requirement: Separators match the highlight
In every session list card, the separators and the active row's highlight SHALL both span the full width of the card.

#### Scenario: Active row between others
- **WHEN** the open chat is in the middle of a card
- **THEN** its highlight and the separators above and below it end at the same edges

### Requirement: A pinned chat is listed once
While a chat is shown in the Pinned card, the drawer SHALL NOT list it in Recent, under its project or under Needs attention.

#### Scenario: Pin and unpin
- **WHEN** the owner pins a chat, and later unpins it
- **THEN** it moves from the list to the Pinned card, and then back to its place in the list

#### Scenario: First pin
- **WHEN** the owner pins the first chat while the list is at its top
- **THEN** the new card is in view

#### Scenario: Every chat of a project is pinned
- **WHEN** all chats of a project that is neither current nor Scratch are pinned
- **THEN** its folder is not shown until one is unpinned

#### Scenario: Pinned folded
- **WHEN** the Pinned card is folded
- **THEN** its chats do not reappear in the lists below

#### Scenario: Search
- **WHEN** the owner searches
- **THEN** pinned chats that match are in the results

### Requirement: Sessions show what each chat is on
Each Mac chat's row in Sessions SHALL show the spec and the claimed bead the chat is on, on a line of their own, and SHALL show no such line when neither is known.
#### Scenario: Spec and bead
- **WHEN** a chat claimed a bead that belongs to an open change
- **THEN** its row names the change and the bead's id
#### Scenario: Bead without a spec
- **WHEN** a chat claimed a bead that belongs to no open change
- **THEN** its row shows the bead's title and id
#### Scenario: Claimed by a later chat
- **WHEN** another chat claims the same bead later, or the bead is closed
- **THEN** the first chat's row no longer shows it
#### Scenario: Touched in passing
- **WHEN** a chat only closed, edited or listed a bead
- **THEN** its row does not show that bead
#### Scenario: Work finished
- **WHEN** the change a chat worked on last has no open tasks or is archived
- **THEN** its row shows no spec
#### Scenario: Older Mac service
- **WHEN** the Mac cannot say what chats are on
- **THEN** the rows are shown as before

### Requirement: A signed-off chat archives itself
When a release is recorded as signed off, the Mac SHALL archive its chat without another question after the agent's reply and everything queued has ended, with the same countdown and Undo as any other archive. It MUST NOT do so while something in the chat still needs it.

#### Scenario: Everything is finished
- **WHEN** the owner confirms the last item, and the issues are closed, the change is archived and the commits are pushed
- **THEN** the agent says what was done, the phone leaves the chat with a ten-second Undo, and the chat is archived

#### Scenario: A step fails
- **WHEN** the release could not be recorded as signed off
- **THEN** the chat stays open

#### Scenario: Something is left
- **WHEN** the agent names other unfinished work in the chat, or its reply asks something, offers a next step, failed or was stopped
- **THEN** the chat stays open

#### Scenario: The owner writes again
- **WHEN** the owner sends a message after the release was signed off and before the chat is archived
- **THEN** the chat stays open

#### Scenario: A routine runs here
- **WHEN** an active routine belongs to the chat
- **THEN** the chat stays open, and the agent says why
