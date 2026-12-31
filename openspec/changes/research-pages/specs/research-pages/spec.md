## ADDED Requirements

### Requirement: An answer can have a page that works
Research SHALL be able to answer with a small page that runs in the chat, looks like the app in light and dark, fits every width from 320, and has no network.

#### Scenario: Using it
- **WHEN** the owner drags, taps or plays in a page
- **THEN** it answers at once, and an up or down drag still scrolls the chat

#### Scenario: Out of sight
- **WHEN** a page is scrolled away or stands still
- **THEN** it draws nothing

#### Scenario: Again later
- **WHEN** he opens the chat on another day
- **THEN** the page works as before

#### Scenario: Small or faint words
- **WHEN** a page has letters under 12 px or words that can hardly be read on their ground
- **THEN** the app makes them readable

### Requirement: The form follows the question
For each question Research SHALL consider words, values, a drawing, a painted plate or a real photo, and SHALL stay with words where a picture would only decorate.

#### Scenario: A plain fact
- **WHEN** he asks for a plain fact, advice or wording
- **THEN** the answer is words, as quickly as before

#### Scenario: The router does not answer
- **WHEN** the decision model is slow or away
- **THEN** the answer begins without its advice

### Requirement: The answer comes first
The short answer SHALL be readable while its picture is still being made, and SHALL NOT move when the picture appears.

#### Scenario: Waiting for a plate
- **WHEN** a plate is being painted
- **THEN** the short answer stands above a waiting card that says what is happening

#### Scenario: It is ready
- **WHEN** the plate has passed
- **THEN** it appears, and its labels and controls follow when the page is written

### Requirement: Living things are painted, and checked
Bodies, animals and plants SHALL be shown as painted textbook plates without words in them. Each MUST pass a judge that is strict about what the picture teaches, generous about the rest, and refuses anything grotesque, sexual or not fit for work.

#### Scenario: A mistake in the focus
- **WHEN** a part that the answer is about has the wrong shape, number, place or attachment
- **THEN** the picture is sent back with corrections or refused

#### Scenario: A small slip beside it
- **WHEN** something outside the focus is a little off
- **THEN** the picture passes

#### Scenario: None is good enough
- **WHEN** three rounds bring no picture that passes
- **THEN** he sees none of them, one quiet line says so, and the answer shows it another way or stays in words

#### Scenario: What it is
- **WHEN** a painted plate is shown
- **THEN** a line under it says that it is painted for this answer and simplified

### Requirement: Painting has a limit
Painting SHALL stay within a limit for an answer and for a day.

#### Scenario: The day's limit is reached
- **WHEN** another plate would go beyond it
- **THEN** Research answers without painting and says so once

### Requirement: A page has the whole screen
A page SHALL open on a full screen from its card and keep its state there and back.

#### Scenario: There and back
- **WHEN** he opens a page he has changed, and goes back
- **THEN** both show the same state, and the chat has not moved

#### Scenario: Unfolded
- **WHEN** the window is wide
- **THEN** the words stand beside the picture

#### Scenario: A change is asked for
- **WHEN** he writes there what should be different
- **THEN** he sees that it is being worked on, and then the changed page
