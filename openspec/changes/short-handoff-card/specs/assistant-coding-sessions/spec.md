## ADDED Requirements

### Requirement: A short approval that unfolds
The approval of a coding session SHALL show, folded, the name, the project, the summary and the buttons in less than one screen of the cover display, whatever the length of the handover. Each part SHALL unfold in place with its markdown drawn. Without a summary the title SHALL stand there, never the long text.

#### Scenario: A long handover
- **WHEN** the handover fills all its fields
- **THEN** the folded card is as high as for a short one

### Requirement: What is approved is what is sent
The owner SHALL be able to read the exact first message of the session before he decides, and the session MUST receive that text unchanged.

#### Scenario: Read and approved
- **WHEN** the owner unfolds the exact text and approves
- **THEN** the first message of the session is that text, character for character

### Requirement: Evidence loads nothing
Text from outside in the approval MUST NOT make the phone load a picture.

#### Scenario: A picture in a mail
- **WHEN** the evidence holds a markdown picture
- **THEN** its address is shown and not fetched
