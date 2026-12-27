# chat-files Specification

## Purpose

How a chat on the Mac is saved as a file from the phone, and how such a file becomes a chat on the Mac again.

## Requirements

### Requirement: A Mac chat can be exported to the phone
Exporting a chat on the Mac SHALL give the phone the file that Pi writes for it, and SHALL leave no file on the Mac.

#### Scenario: Export and save
- **WHEN** the owner exports a Mac chat
- **THEN** the export row appears with the file, and Save to Downloads writes that file

#### Scenario: The chat cannot be reached
- **WHEN** the Mac refuses or the connection fails
- **THEN** a message says that the export did not work, and no row appears

### Requirement: A file can be imported into a Mac project
Importing SHALL send a picked file to the Mac, open it as a chat of the open project, and remove the sent copy.

#### Scenario: Picked on the phone
- **WHEN** the owner picks an exported `.jsonl` in a Mac chat
- **THEN** its conversation opens in the project that was open

#### Scenario: A path
- **WHEN** the owner types `/import notes/chat.jsonl` in a Mac chat
- **THEN** the path is read from the project's folder on the Mac
