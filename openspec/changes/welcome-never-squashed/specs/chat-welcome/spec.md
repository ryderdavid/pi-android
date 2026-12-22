# Spec Delta

## Purpose

Keep the empty-chat welcome legible at any height.

## ADDED Requirements

### Requirement: Welcome pieces are whole or absent
The empty-chat welcome SHALL draw each of its pieces at its full natural height or leave it out. It MUST NOT compress, crop or overlap a piece because of limited height.

#### Scenario: Keyboard open with a long draft
- **WHEN** the space between the top bar and the composer is shorter than the emblem
- **THEN** the emblem is not shown, and no cropped part of it is visible

#### Scenario: Images attached
- **WHEN** attachments reduce the space so not every piece fits
- **THEN** the folder row, if shown, has its normal height with a readable folder name

#### Scenario: Space returns
- **WHEN** the keyboard closes or the attachments are removed
- **THEN** the pieces that fit again are shown at full size

### Requirement: Fixed drop order
When space is short the welcome SHALL leave out pieces in this order: quick folders or starters, emblem, greeting, folder row.

#### Scenario: Slightly too short
- **WHEN** everything except the quick row fits
- **THEN** only the quick row is left out
