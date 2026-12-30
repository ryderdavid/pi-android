## MODIFIED Requirements

### Requirement: Same names in the chat's model picker
The chat's model picker SHALL show each model's maker icon, with the serving service's icon at its corner when that is another one, its short name with the family, and its full id.

#### Scenario: Finding a model by its full name
- **WHEN** the owner searches for a word that the short name leaves out
- **THEN** the model is still found
