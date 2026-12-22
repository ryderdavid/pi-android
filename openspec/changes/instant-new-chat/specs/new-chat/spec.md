# Spec Delta

## Purpose

Starting a new chat feels immediate and never loses or misdelivers what the owner writes.

## ADDED Requirements

### Requirement: A new chat appears immediately
When the owner starts a new chat, the app SHALL show an empty chat without waiting for the session to open.

#### Scenario: Previous session is busy on the computer
- **WHEN** the owner starts a new chat while a turn is running
- **THEN** the empty chat is shown at once, the running turn continues, and no boot or reconnect page replaces the chat

#### Scenario: Previous session is idle
- **WHEN** the owner starts a new chat from an idle conversation
- **THEN** the previous messages and title disappear at once

### Requirement: Early input reaches only the new session
Input submitted before the new session is ready MUST be delivered to the new session in order, and MUST NOT reach the previous session.

#### Scenario: Send before ready
- **WHEN** the owner sends a message while the session is still opening
- **THEN** the message is shown in the new chat and delivered once when the session is ready

### Requirement: A failed open loses nothing
If the new session cannot be opened, the app SHALL say so and return unsent messages and images to the composer.

#### Scenario: Computer unreachable
- **WHEN** opening the session fails after the owner sent a message
- **THEN** the empty chat is dismissed, an error is shown, and the message is back in the composer unsent

### Requirement: A new chat is a new session
A new chat MUST start an empty session, whichever process opens it and whatever the resume-last-session setting is.

#### Scenario: Started beside a running conversation
- **WHEN** a new chat opens in its own process in the same folder as a running conversation
- **THEN** it has a different session and none of the earlier messages
