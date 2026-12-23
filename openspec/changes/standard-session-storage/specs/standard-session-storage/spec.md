## ADDED Requirements

### Requirement: Mac chats use Pi's standard folders
Chats created, forked, imported or moved to a project on the Mac SHALL be stored in the folder Pi uses by default for that chat's project. This SHALL include Scratch. An explicitly configured session folder SHALL keep its current behavior.

#### Scenario: New project chat
- **WHEN** the owner sends the first message in a new `pi-android` chat from the phone
- **THEN** desktop Pi run in the `pi-android` folder lists that chat without extra options

#### Scenario: New Scratch chat
- **WHEN** the owner starts a Scratch chat from the phone
- **THEN** desktop Pi run in the Scratch folder lists that chat

#### Scenario: Move to project
- **WHEN** the owner moves a Scratch chat to a project
- **THEN** the copy is stored in that project's standard folder

#### Scenario: Engine on the phone
- **WHEN** a chat runs on the phone's own engine
- **THEN** it is stored and listed as before

### Requirement: Both layouts are listed
On the Mac, listing, searching, previewing, opening, renaming and deleting SHALL work for chats in standard project folders and in the old `sessions` and `knowledge-sessions` folders. Each chat SHALL appear once. Paths outside those folders SHALL be refused.

#### Scenario: Chat started on the desktop
- **WHEN** the owner starts a `thought-catalog` chat in desktop Pi and opens the Sessions drawer on the phone
- **THEN** the chat is listed under `thought-catalog` and can be opened

#### Scenario: Old and standard chats together
- **WHEN** a project has chats in both layouts
- **THEN** both are listed in one group, and continuing the latest chat picks the most recent of either

### Requirement: Scratch chats keep their workspace
A chat in `knowledge-sessions`, or whose recorded folder is the Scratch folder or a former path of it, SHALL be listed under Scratch and SHALL open in Scratch with its folder trusted.

#### Scenario: Moved Scratch chat
- **WHEN** a Scratch chat has been moved to its standard folder and the owner opens it from a project
- **THEN** the phone switches to Scratch and shows its transcript

#### Scenario: Wrong workspace
- **WHEN** a client asks to open a project's chat in Scratch
- **THEN** the daemon refuses

### Requirement: Existing chats are moved safely
The daemon SHALL offer a preview, an apply and an undo for moving old-layout chats to standard folders. Apply SHALL back up each file first, SHALL NOT overwrite a file, and SHALL NOT change message content, session IDs or modification times. References to a moved parent chat SHALL be updated.

#### Scenario: Preview
- **WHEN** the owner runs the preview
- **THEN** it reports each move, skip and parent update, and changes nothing

#### Scenario: Live chat
- **WHEN** a chat is open in any daemon process
- **THEN** it is skipped and reported, and a later run moves it once it is idle

#### Scenario: Interrupted run
- **WHEN** the move stops partway and is run again
- **THEN** it finishes with every chat present exactly once

#### Scenario: Name already taken
- **WHEN** a file with the same name exists at the destination
- **THEN** both files are left as they are and the conflict is reported

#### Scenario: Undo
- **WHEN** the owner undoes the move after adding messages to a moved chat
- **THEN** the idle chat returns to its old folder with the new messages kept

### Requirement: Old paths still work
A request naming a moved chat by its old path SHALL reach the same chat.

#### Scenario: Cached list
- **WHEN** the phone opens a chat from a list saved before the move
- **THEN** the chat opens, and no second copy is created
