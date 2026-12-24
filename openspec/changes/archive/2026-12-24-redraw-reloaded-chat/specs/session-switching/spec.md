## ADDED Requirements

### Requirement: A chat reloaded by an extension is redrawn
When an extension reloads the chat on screen or moves it to another branch, the app SHALL show the messages of the reloaded chat without the owner reopening it, and SHALL keep the text in the composer.

#### Scenario: Taking over a chat
- **WHEN** a chat was continued in desktop Pi and the owner syncs it on the phone
- **THEN** the messages added in desktop Pi appear in order, once each, and the composer text is unchanged

#### Scenario: Older Mac or app
- **WHEN** only one of the Mac and the app has this change
- **THEN** both work as before

### Requirement: A message handled by an extension is not shown as sent
When an extension handles or refuses a message so that Pi does not add it to the chat, the app SHALL remove it from the messages and SHALL keep the extension's notice.

#### Scenario: Refused message
- **WHEN** the owner sends a message that `pi-turn-lock` refuses
- **THEN** the notice is shown, the text is in the composer, and no sent message is shown
