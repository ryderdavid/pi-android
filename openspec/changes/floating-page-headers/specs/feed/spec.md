## MODIFIED Requirements

### Requirement: The filters stay
The title, the status line and the filters of the feed SHALL stand in one floating pill that stays while the list scrolls. The list SHALL pass behind it to the top of the screen and fade as a chat does. The filters SHALL stand side by side where all of them fit, and SHALL be one drop-down otherwise. The header MUST NOT change between the two because of another status line.

#### Scenario: Far down
- **WHEN** the owner has scrolled down and chooses News
- **THEN** he sees only news, from the top

#### Scenario: A narrow phone
- **WHEN** the four filters do not fit
- **THEN** one button shows the chosen filter and opens all four

### Requirement: When it was updated
The feed SHALL say under its title, in a few words, when it was updated, that it is looking, or that it did not work. The reason of a failure SHALL be in What it follows.

#### Scenario: The last update failed
- **WHEN** the last update did not work
- **THEN** the line under the title says so in the warning colour

## ADDED Requirements

### Requirement: What he has not seen is counted
The header of the feed SHALL show how many open items the owner has not seen. An item counts as seen once its headline was on the screen for a second. At none the feed's icon SHALL stand there.

#### Scenario: Reading on
- **WHEN** six items are new and two headlines have been on the screen for a second
- **THEN** the number is four, also after the app was started again

#### Scenario: After the update of the app
- **WHEN** the app counts for the first time
- **THEN** what he had seen before does not count
