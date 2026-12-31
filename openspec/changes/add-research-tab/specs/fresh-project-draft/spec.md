## MODIFIED Requirements

### Requirement: Project selection belongs to the draft
Where Research is there, a new coding chat SHALL always have a project, and choosing one SHALL preserve the draft. Without Research the row SHALL clear to no project as before.

#### Scenario: No project known yet
- **WHEN** the owner starts a coding chat and no project was ever used
- **THEN** he is asked for one, and what he wrote is kept

#### Scenario: Change or add a folder
- **WHEN** the owner taps the folder
- **THEN** the sheet lists known projects with the current selection checked, followed by Add folder to choose another available Mac folder
- **AND** picking starts empty in that folder without resuming its last chat, while dismissal preserves the original choice

#### Scenario: Clear the inherited project
- **WHEN** the Mac does not know Research and the owner taps the row's clear action
- **THEN** a fresh Scratch chat opens with the same draft and no picker
