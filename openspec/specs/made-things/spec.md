# made-things Specification

## Purpose

The gallery of everything the assistant and his specialists made for the owner: what is in it, how it is narrowed, and how the owner keeps order.

## Requirements

### Requirement: Everything made is in one place
The app's bar SHALL offer Artifacts, a gallery of the spaces, reports and cards made for the owner, with a preview and a name of at most three words for each. Cards that only ask something MUST NOT be in it.

#### Scenario: After the conversation was cleared
- **WHEN** the owner clears the conversation and opens the gallery
- **THEN** what was made before is still there

#### Scenario: Shown several times
- **WHEN** the assistant shows the same space or card again
- **THEN** it is in the gallery once, at the time it last changed

### Requirement: The owner narrows it with one tap
The gallery SHALL filter by type, by time and by who made a thing, SHALL sort and group, and SHALL search names and contents. A filter that would find nothing MUST NOT be offered.

#### Scenario: Two filters
- **WHEN** the owner chooses Spaces and Past 30 days
- **THEN** only spaces changed in that time are shown, and one line says how many

### Requirement: The owner keeps order
The owner SHALL be able to pin, rename and archive a thing and to take an archived one back. This MUST NOT change the thing itself.

#### Scenario: Archived by mistake
- **WHEN** the owner archives a thing
- **THEN** he can undo it at once, and later under Archived

### Requirement: Looking changes nothing
Making a preview MUST NOT save anything in a space, and a card opened from the gallery MUST NOT send anything.

#### Scenario: A page that saves when it starts
- **WHEN** the preview of such a page is made
- **THEN** its data on the Mac is unchanged
