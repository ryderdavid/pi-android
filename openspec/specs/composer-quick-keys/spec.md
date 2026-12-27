# composer-quick-keys Specification

## Purpose

What the keys of the message box type, how commands are found and picked, and where the cursor is afterwards.

## Requirements

### Requirement: Command picker
The message box SHALL have a `/ Commands` pill that opens all commands in a picker covering the message box and the screen above the keyboard. Its search SHALL be at the bottom, above the keyboard, and have the keyboard at once.
#### Scenario: Searching
- **WHEN** the owner types part of a name and presses Enter
- **THEN** the closest command, marked in the list, is picked
#### Scenario: Closing
- **WHEN** the owner closes the picker without picking
- **THEN** the text in the message box is unchanged

### Requirement: Picking
A picked command SHALL run, or wait in the message box for its arguments, when the box is empty. With text in the box, it MUST be typed at the cursor, except the app's own commands, which run and leave the text alone.
#### Scenario: In the middle of a text
- **WHEN** the cursor is inside a text and the owner picks an extension, template or skill command
- **THEN** its name is typed there with the cursor behind it, and the text before and after it is unchanged
#### Scenario: The app's own command
- **WHEN** there is text in the box and the owner picks `/model`
- **THEN** the model picker opens and the text is still there

### Requirement: Keys move the cursor
The keys of the message box SHALL leave the cursor right behind what they typed, also after the app has opened a chat of another workspace.
#### Scenario: Mention in a text
- **WHEN** the cursor is inside a text and the owner taps `@`
- **THEN** the character is typed there and the next letters follow it
