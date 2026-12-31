## ADDED Requirements

### Requirement: A job at work can be told at a glance
The Team page SHALL show a job at work with a bold title, its activity in the accent colour and an arrow, and SHALL NOT mark the names of those at work with a colour.

#### Scenario: Tilly works
- **WHEN** Tilly looks at mail
- **THEN** her job stands under "At work now" with its activity in the accent colour, and her name in the row looks like the others

### Requirement: The model has a name
The page of a specialist SHALL name the model it thinks with, also when that is the assistant's.

#### Scenario: Like the assistant
- **WHEN** Pavo has no model of his own
- **THEN** "Thinks with" shows the assistant's model, and "Like Barnacles" beside it
