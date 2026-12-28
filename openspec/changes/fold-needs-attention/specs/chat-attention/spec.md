## ADDED Requirements

### Requirement: The attention section folds into its header
The owner SHALL be able to fold the drawer's attention section by its header, as with Pinned. While folded only the header SHALL remain, with the number of chats and the title and status of the most recent one.

#### Scenario: Folded
- **WHEN** seven chats need attention and the owner folds the section
- **THEN** one header row remains, with the number seven and the most recent chat's title and status

#### Scenario: Something new while folded
- **WHEN** another chat needs attention while the section is folded
- **THEN** the header names that chat, and the section stays folded

#### Scenario: Unfold
- **WHEN** the owner taps the folded header
- **THEN** the full rows are shown again
