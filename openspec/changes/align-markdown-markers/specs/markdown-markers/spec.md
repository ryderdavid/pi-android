## ADDED Requirements

### Requirement: First-line markers
The Markdown renderer SHALL place bullets and task checkboxes at the optical center of the first text line.

#### Scenario: Wrapped list text
- **WHEN** a list starts with bold or ordinary text and wraps
- **THEN** the marker follows the first baseline, independent of later lines.
