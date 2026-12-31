## ADDED Requirements

### Requirement: Sent image captions
User bubbles SHALL show authored text and attached thumbnails without generated image labels.

#### Scenario: Typed brackets
- **WHEN** a user sends literal `[image]` with an image
- **THEN** the caption contains the typed word exactly once and the thumbnail remains
