## ADDED Requirements

### Requirement: The filters stay
The filters of the feed SHALL stand under its title at the height of those in Sessions and SHALL stay there while the list scrolls.

#### Scenario: Far down
- **WHEN** the owner has scrolled down and taps News
- **THEN** he sees only news, from the top

### Requirement: When it was updated
The feed SHALL say under its title when it was updated, that it is looking, or what went wrong.

#### Scenario: The last update failed
- **WHEN** the last update did not work
- **THEN** the line under the title says so in the warning colour

### Requirement: The button says what he gets
An idea SHALL be able to carry the words of its button, at most 24 characters. Without them the button SHALL say "Start".

#### Scenario: A plot
- **WHEN** an idea came with "Plot it"
- **THEN** its button says "Plot it", and a tap starts the idea as before
