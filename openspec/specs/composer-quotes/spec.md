# composer-quotes Specification

## Purpose

How quoted lines look and are edited in the message box.

## Requirements

### Requirement: Quotes look like quotes
Lines of the draft that start with `> ` SHALL be drawn without that marker, in the quote colour, with the bar and tint of quotes in replies, whether they were quoted from a message, pasted or typed. A draft that is a bash command SHALL be drawn as typed.

#### Scenario: Quoting a reply
- **WHEN** the owner quotes a block of several wrapped lines
- **THEN** it appears as one quote with a bar along its whole height, and the cursor is below it

#### Scenario: Pasting
- **WHEN** text with `> ` lines is pasted into the message box
- **THEN** those lines are drawn as quotes

### Requirement: The draft is unchanged
The text that is sent, copied from the message box or kept as a draft MUST keep its `> ` markers.

#### Scenario: Sending
- **WHEN** the owner sends a draft with a quote
- **THEN** the message contains the quote as Markdown

### Requirement: Leaving a quote
Backspace at the start of a quoted line SHALL turn it back into plain text, and Enter SHALL start a plain line.

#### Scenario: Backspace
- **WHEN** the cursor is at the start of a quoted line and the owner presses Backspace
- **THEN** the line is no longer drawn as a quote and none of its words are lost
