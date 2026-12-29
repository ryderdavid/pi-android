# live-following Specification

## Purpose

A chat that is open in several places shows the work of the copy that is driving, live and read-only, until the owner takes it over.

## Requirements

### Requirement: A copy that isn't driving shows the chat live
While a chat is open on the phone and Pi works on it in another process on the Mac, the phone SHALL show the owner's message, the reply as it is written, and tool calls with their output, without the owner doing anything.

#### Scenario: Reply on the computer
- **WHEN** the chat is open on the phone and the owner sends a message in desktop Pi
- **THEN** the message and the growing reply appear on the phone, and each message appears once

#### Scenario: Opened halfway
- **WHEN** the owner opens the chat on the phone while desktop Pi is replying
- **THEN** the earlier messages are shown, the chat shows that Pi is working, and the rest of the reply arrives live

#### Scenario: Older copy on the computer
- **WHEN** the working copy can't stream
- **THEN** each finished message appears within a few seconds

#### Scenario: The working copy dies
- **WHEN** the process that works ends in the middle of a reply
- **THEN** the phone stops showing the chat as working

### Requirement: Following doesn't give control
Following SHALL NOT let a copy add to the chat. Messages stay refused until the other copy is idle and the owner takes the chat over.

#### Scenario: Message while following
- **WHEN** the owner sends a message on the phone while desktop Pi is replying
- **THEN** it is refused with the text back in the composer, and the live reply goes on

#### Scenario: Taking over
- **WHEN** desktop Pi has finished and the owner accepts taking over
- **THEN** the phone shows the same messages, once each, and the next message continues from them

#### Scenario: Stop
- **WHEN** the owner taps Stop while following
- **THEN** a notice says where Pi is working, and the reply goes on

### Requirement: The phone's earlier and later reads agree
While a copy is behind, reading the chat again (reconnecting, scrolling up, the session tree) SHALL include the followed messages.

#### Scenario: Reconnect after a followed reply
- **WHEN** the phone reconnects after a reply it followed
- **THEN** the reply is still there

### Requirement: A followed turn is not the phone session's own
A followed turn SHALL NOT raise an attention alert for the following session, nor delay its move to a newer daemon.

#### Scenario: Finished on the computer
- **WHEN** a followed reply finishes
- **THEN** no alert is recorded by the following session
