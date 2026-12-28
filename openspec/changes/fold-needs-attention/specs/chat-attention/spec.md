## ADDED Requirements

### Requirement: The attention section folds into a summary
The owner SHALL be able to fold the drawer's attention section by its header, as with Pinned. While folded it SHALL show the number of chats and up to three of them on one line each, most urgent first, and SHALL say how many more there are.

#### Scenario: More than three
- **WHEN** seven chats need attention and the section is folded
- **THEN** the three most urgent are shown on one line each, followed by "+4 more"

#### Scenario: Three or fewer
- **WHEN** at most three chats need attention and the section is folded
- **THEN** each has its line and nothing says "more"

#### Scenario: Open from the summary
- **WHEN** the owner taps a line of the summary
- **THEN** that chat opens

#### Scenario: New question while folded
- **WHEN** a chat asks something while the section is folded
- **THEN** it takes its place among the lines without unfolding the section

#### Scenario: Unfold
- **WHEN** the owner taps the header or "+N more"
- **THEN** the full rows are shown again
