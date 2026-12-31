# golden-screens Specification

## Purpose
How every screen of the finished app looks, which code draws it, and how a change is held against that.

## Requirements

### Requirement: Every screen has a golden or a reason
Every screen and sheet in the app's code SHALL have a golden, or be listed as missing with the reason.

#### Scenario: A new sheet
- **WHEN** a sheet is added without a golden
- **THEN** `goldens.mjs status` names it

### Requirement: A golden names its code
A golden SHALL name the source files that drew it, with their hashes and the release it was taken from.

#### Scenario: A shared part changes
- **WHEN** the file of a shared button changes
- **THEN** `goldens.mjs stale` names every golden in which that button was drawn

### Requirement: A golden can be checked
The tool SHALL take a golden again on the reference phone and say whether it looks the same, and where it does not.

#### Scenario: Something has moved
- **WHEN** a part stands more than 1 dp elsewhere
- **THEN** the check fails and names the part

### Requirement: Nothing private
Goldens SHALL hold only practice data and no private artwork.

#### Scenario: The crew
- **WHEN** a screen with the crew's figures is recorded
- **THEN** neutral icons stand in their place
