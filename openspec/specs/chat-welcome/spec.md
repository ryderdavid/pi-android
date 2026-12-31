# chat-welcome Specification

## Purpose
What an empty coding chat shows before the first message.

## Requirements

### Requirement: The pi is part of the page
An empty chat SHALL show the brand's pi as a groove in the page, made only of light and shadow in tones of the theme, and SHALL NOT show the app icon.

#### Scenario: Another theme
- **WHEN** the owner changes the theme
- **THEN** the groove is a darker and a lighter tone of the new page

#### Scenario: Little room
- **WHEN** the keyboard leaves too little room
- **THEN** the pi is left out as a whole
