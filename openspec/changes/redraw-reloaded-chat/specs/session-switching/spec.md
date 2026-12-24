## ADDED Requirements

### Requirement: A chat reloaded by an extension is redrawn
When an extension reloads the chat on screen or moves it to another branch, the app SHALL show the messages of the reloaded chat without the owner reopening it, and SHALL keep the text in the composer.

#### Scenario: Taking over a chat
- **WHEN** a chat was continued in desktop Pi and the owner syncs it on the phone
- **THEN** the messages added in desktop Pi appear in order, once each, and the composer text is unchanged

#### Scenario: Older Mac or app
- **WHEN** only one of the Mac and the app has this change
- **THEN** both work as before
