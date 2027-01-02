## ADDED Requirements

### Requirement: The pictures of a card open
A tap on a loaded picture in a card SHALL open it whole in the app's picture viewer, with the other loaded pictures of that card beside it in the order in which they stand. A picture inside something that is tapped itself MUST NOT take its tap.

#### Scenario: A gallery
- **WHEN** a card has eight photos and the owner taps the third
- **THEN** the viewer shows the third of eight, and a swipe leads to the fourth

#### Scenario: A photo in a link
- **WHEN** a photo stands inside a link and the owner taps it
- **THEN** the page opens, as before
