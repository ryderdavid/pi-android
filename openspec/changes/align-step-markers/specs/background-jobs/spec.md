## ADDED Requirements

### Requirement: First-line step alignment
Job and chat progress rows SHALL center their indicators and any elapsed time on the first label line.

#### Scenario: Single line
- **WHEN** a step is running, completed, pending or failed
- **THEN** the indicator and time align with the label center regardless of font scale.

#### Scenario: Long step
- **WHEN** a label wraps or has a detail below it
- **THEN** the indicator and time remain centered on the first line rather than the entire block.
