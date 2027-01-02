# graphics-library Specification

## Purpose

Graphics in answers that the owner can judge, and have drawn again with his note.

## Requirements

### Requirement: A graphic can be redrawn with his note
After a thumb down with words on a graphic of Research, the app SHALL offer to redraw it with them, and SHALL NOT redraw without his tap.

#### Scenario: He sends a note
- **WHEN** he sends what he did not like
- **THEN** the verdict and his words are kept in the library
- **AND** the strip says "Thanks, noted" and offers Redraw

#### Scenario: Only a thumb
- **WHEN** he taps the thumb down and writes nothing, or likes the graphic
- **THEN** nothing is offered

#### Scenario: It is redrawn
- **WHEN** he taps Redraw
- **THEN** the present graphic stays, dimmed, until the new one is complete, and the new one takes its place

#### Scenario: He stops it, or it fails
- **WHEN** he stops the redraw, or no sound graphic comes of it
- **THEN** the graphic stands as before, and he can start it again

#### Scenario: Only what was read
- **WHEN** the graphic is redrawn
- **THEN** it holds only values that were in it or were read for its answer

### Requirement: Versions of a graphic
A graphic with several versions SHALL show the history icon with the number of the one he sees, and SHALL let him see each of them.

#### Scenario: The list
- **WHEN** he taps the badge
- **THEN** the versions are listed, the newest first, each with the note that led to it

#### Scenario: An older one
- **WHEN** he looks at an older version
- **THEN** the badge has the accent colour, and the thumbs show his verdict on that version

#### Scenario: Another day
- **WHEN** he opens the chat again
- **THEN** the newest version stands in the answer, with its number

#### Scenario: On the full screen
- **WHEN** he asks there for a change of a page
- **THEN** it becomes the next version of it
