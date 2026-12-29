# handoff-links Specification

## Purpose

Lets the owner recognise the chat that a handoff opened, and go from the original chat to it and back.

## Requirements

### Requirement: A worker chat has a recognisable name from the start
The Mac SHALL name the conversation of a handoff when it opens, before any message is sent, with the title of the plan, or with the change name when an existing change is continued. It SHALL NOT rename a conversation that already existed.

#### Scenario: New change
- **WHEN** the owner sets up a brief titled "Offline history" and the new chat opens
- **THEN** the chat is called "Offline history" before its first message and during its first turn

#### Scenario: Continued change
- **WHEN** the owner continues the change `add-offline-history` in a new chat
- **THEN** that chat is called `add-offline-history`

### Requirement: The Mac keeps both ends of a handoff
The Mac SHALL record the original chat and the worker chat of each confirmed handoff, and SHALL keep the link across restarts, closed chats and moved files. The worker SHALL be the conversation in which the first turn of the reserved session begins. Failing to record SHALL NOT make the handoff fail.

#### Scenario: Another conversation is opened first
- **WHEN** the reserved session opens one conversation, then another, and the first message is sent in the second
- **THEN** the second is the worker

#### Scenario: Several workers
- **WHEN** one chat has started two handoffs
- **THEN** both are linked to it

#### Scenario: Never started
- **WHEN** a worker chat never got a message and its process has ended
- **THEN** it is not offered

### Requirement: The original chat leads to its workers
The card of a brief SHALL name the chat that works on it and say whether it is working, waiting for the owner, idle or not started, and its button SHALL open exactly that chat. Every worker SHALL also be reachable from the status strip.

#### Scenario: Tapping the card
- **WHEN** the owner taps "Open worker chat" on the card while the worker's turn runs
- **THEN** that chat opens and its turn goes on

#### Scenario: Continued change
- **WHEN** the original chat started a continue handoff, which has no card
- **THEN** the status strip offers the worker

### Requirement: A worker chat leads back
The status strip of a worker chat SHALL name the original chat and open it on a tap.

#### Scenario: Going back
- **WHEN** the owner taps "From: …" in a worker chat
- **THEN** the original chat opens

#### Scenario: Older Mac service
- **WHEN** the Mac does not know links
- **THEN** the card and the strip are as before
