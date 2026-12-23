# studio-attachments Specification

## Purpose

Defines how a file attached on the phone reaches the Mac and is named in a message to a Mac session.

## Requirements

### Requirement: Attached files reach the Mac
In a Mac session the app SHALL send each attached or shared file to the Mac, and the message SHALL name it by the path the Mac returned.

#### Scenario: Attach and send
- **WHEN** the owner attaches a zip in a Mac session and sends a message
- **THEN** the path in the message holds the same bytes on the Mac

#### Scenario: Shared from another app
- **WHEN** a file is shared into Pi Studio during a Mac session
- **THEN** it is sent to the Mac in the same way

#### Scenario: Session on the phone
- **WHEN** a file is attached in a session on the phone's own engine
- **THEN** it is copied into the phone's workspace as before and nothing is uploaded

### Requirement: Visible progress and recovery
The file's chip SHALL show progress, and SHALL let the owner cancel, or retry after a failure.

#### Scenario: Connection drops
- **WHEN** the connection fails during an upload
- **THEN** the chip says the file did not reach the Mac and offers Retry

#### Scenario: Removed before sending
- **WHEN** the owner removes a file before sending
- **THEN** its upload stops, and a copy that had arrived is deleted from the Mac

### Requirement: No message names a missing file
A message SHALL NOT be sent while any of its files is uploading, failed, or prepared for a different device.

#### Scenario: Send while uploading
- **WHEN** the owner taps Send during an upload
- **THEN** nothing is sent, the draft stays, and the app says which file is not ready

#### Scenario: Older Mac daemon
- **WHEN** the daemon has no upload route
- **THEN** the chip says Pi Studio on the Mac needs an update

### Requirement: Safe storage
The daemon SHALL store uploads privately outside every project, SHALL NOT overwrite a file, and SHALL NOT leave a partial file at a path it returned.

#### Scenario: Same name twice
- **WHEN** two files named report.pdf are uploaded
- **THEN** both are kept and each has its own path

#### Scenario: Hostile name
- **WHEN** the name contains a path, control characters or leading dots
- **THEN** the file is stored under a cleaned name inside its own folder

#### Scenario: Interrupted or too large
- **WHEN** an upload is cut off or passes the size limit
- **THEN** it is refused and nothing is left behind

#### Scenario: No token
- **WHEN** a request has no valid token
- **THEN** it is refused before any byte is stored
