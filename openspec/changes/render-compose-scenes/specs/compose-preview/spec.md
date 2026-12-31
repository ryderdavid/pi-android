## ADDED Requirements

### Requirement: Local Compose scenes
The Mac renderer SHALL draw arbitrary registered Compose content using supplied state and viewport without requiring a phone or a card schema.

#### Scenario: Preview screen
- **WHEN** a local request selects a known scene, size, theme and state
- **THEN** the renderer returns a PNG at the requested size

#### Scenario: Unknown scene
- **WHEN** a local request names an unregistered scene
- **THEN** the worker rejects it without evaluating source or loading a class by name

#### Scenario: Ordinary card
- **WHEN** the daemon starts the worker normally
- **THEN** it only accepts the established card protocol
