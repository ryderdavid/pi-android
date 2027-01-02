# mockup-kit Specification

## Purpose

What the kit of this app holds, how each part is proven against the app, and how a mock starts from it.

## Requirements

### Requirement: A mock starts from today
A mock of a screen of the app SHALL be made of the kit's parts and compared with a fresh picture of that screen before anything new is added to it.

#### Scenario: The Feed
- **WHEN** the Feed is recreated from the kit
- **THEN** it is compared with a fresh picture of `feed/stream`, and every difference is named

### Requirement: Stop and the crew
The kit SHALL have the Stop button and the crew's figures with their rings, each proven against the app's component in light and dark.

#### Scenario: Stop
- **WHEN** a mock shows an assistant at work
- **THEN** the message box can show Stop with its turning ring, and pressing it says so to the mock

#### Scenario: Somebody works
- **WHEN** a figure or the Team button is given as busy
- **THEN** the ring of the app goes round it

### Requirement: Nothing private in the kit
The kit SHALL hold no private artwork.

#### Scenario: A figure
- **WHEN** a figure of the crew is drawn
- **THEN** it is the neutral one that the app shows without artwork
