# folded-answers Specification

## Purpose

Keeps the chat short when a card already answers: which text is folded behind More, what is never folded, and that the full text stays available.

## Requirements

### Requirement: The full text under a card is folded
When an answer marks its full text and a card stands before it, the app SHALL show only the text before the mark and a More link, which opens the full text in place. The text MUST NOT get a card of its own.

#### Scenario: More and Less
- **WHEN** the owner taps More and then Less
- **THEN** the full text opens below the summary and folds again, and the summary is in view

#### Scenario: No mark or no card
- **WHEN** an answer has no mark, or a mark without a card before it
- **THEN** all of its text is shown

### Requirement: Nothing that matters is folded
Cards SHALL never be folded. Writers MUST be told to keep warnings, unconfirmed facts and what the owner has to do outside the folded text.

#### Scenario: A question after the text
- **WHEN** a card follows the full text
- **THEN** the card is visible while the text is folded

### Requirement: The full text stays available
Copying, selecting and reading aloud SHALL use the full text without the marks.

#### Scenario: Copy a folded answer
- **WHEN** the owner copies an answer whose text is folded
- **THEN** the whole text is copied and no mark is in it
