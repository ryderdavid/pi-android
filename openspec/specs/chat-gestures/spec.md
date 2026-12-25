# chat-gestures Specification

## Purpose

Defines the swipes in the chat: which touches pull the Sessions drawer in and out, and how the chat menu opens from the composer.

## Requirements

### Requirement: The Sessions drawer follows a swipe
A mostly horizontal rightward swipe in the chat SHALL pull the Sessions drawer in under the finger from any starting point outside the system back zone, including on tappable content and while the transcript is moving. A leftward swipe in the open drawer SHALL push it out the same way.

#### Scenario: Swipe starts on a card
- **WHEN** the owner swipes right starting on a tool card, a button or message text
- **THEN** the drawer follows the finger and the item is not tapped

#### Scenario: Flick
- **WHEN** the owner flicks right quickly over a short distance
- **THEN** the drawer opens

#### Scenario: Changed their mind
- **WHEN** the owner pulls the drawer part way and moves back before letting go
- **THEN** the drawer closes and the chat is unchanged

#### Scenario: Unfolded
- **WHEN** the device is unfolded and the owner swipes right starting on the side pane
- **THEN** the drawer follows the finger at the same speed

#### Scenario: Reading
- **WHEN** a swipe is more vertical than horizontal
- **THEN** the transcript scrolls and the drawer does not appear

#### Scenario: Wide code
- **WHEN** the owner swipes right on a code block that is scrolled to the right
- **THEN** the code scrolls and the drawer does not appear

### Requirement: Swiping up on the composer opens the chat menu
Swiping up on the composer SHALL open the chat menu whether the composer is folded or not, and SHALL NOT unfold it. Tapping the folded composer SHALL still unfold it.

#### Scenario: Folded composer
- **WHEN** the composer is folded and the owner swipes up on it
- **THEN** the chat menu opens in that one swipe

### Requirement: The swipe works in the agent's chat
The agent's chat SHALL open the Sessions drawer with the same rightward swipe as every other chat.

#### Scenario: Swipe in his chat
- **WHEN** the owner swipes right in the agent's chat
- **THEN** the drawer follows the finger and opens over his chat
