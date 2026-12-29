# assistant-attachments Specification

## Purpose

How the owner sends pictures and files with a message to his assistant, and what the assistant can do with them.

## Requirements

### Requirement: Attach files to a message for the assistant
The assistant's message box SHALL let the owner attach pictures, videos and any other file, with or without text, and SHALL NOT send while one of them has not arrived on the Mac.

#### Scenario: A photo without words
- **WHEN** the owner attaches a photo and taps Send without text
- **THEN** the message is sent and the assistant sees the photo

#### Scenario: Upload fails
- **WHEN** the connection drops during an upload
- **THEN** the chip offers a retry and Send is not available

#### Scenario: Removed before sending
- **WHEN** the owner removes a file
- **THEN** it is not sent and its copy on the Mac is deleted

#### Scenario: The assistant cannot take files yet
- **WHEN** the Mac does not say that he can
- **THEN** there is no attach button

### Requirement: The assistant can use the files
An attached file SHALL be readable in the assistant's own computer under the path his message names, whenever he uses it.

#### Scenario: A document
- **WHEN** the owner attaches a PDF and the assistant runs a command on it
- **THEN** the command finds the same bytes

#### Scenario: His computer was built anew
- **WHEN** the copy is gone and he uses the file again
- **THEN** it is copied again

#### Scenario: Cannot be copied
- **WHEN** the copy fails
- **THEN** the tool does not run and he is told the reason

### Requirement: Only files the owner sent to him
Only files that a message of the owner in this conversation names SHALL be copied.

#### Scenario: A file of a coding chat
- **WHEN** a tool of his names an upload that was not sent to him
- **THEN** nothing is copied

### Requirement: Attachments in the conversation
The conversation SHALL show attached pictures as pictures and other files by name and size, also after a restart of the app or the Mac.

#### Scenario: Open a picture
- **WHEN** the owner taps an attached picture
- **THEN** it opens full screen

#### Scenario: Sent once
- **WHEN** a message with a picture is sent and his process restarts
- **THEN** he is asked once, and the message is shown once

### Requirement: Fields and commands take no files
Words for a waiting field and commands SHALL be sent without the attached files, which stay for the next message.

#### Scenario: A field waits
- **WHEN** files are attached and the owner types the answer to a field
- **THEN** only the words go to the field and the files stay
