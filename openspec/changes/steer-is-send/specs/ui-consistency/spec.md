## MODIFIED Requirements

### Requirement: Send and Stop can be found by name
Send and Stop in every message box SHALL be exposed to accessibility services as buttons with their name as content description, and as disabled when they cannot be pressed. While a chat works and its message box offers Steer and Follow-up in place of Send, Steer SHALL be the button named "Send", with "Steer" as the description of its action.

#### Scenario: Another app looks for Send
- **WHEN** there is text in any message box and an accessibility service looks for a button named "Send"
- **THEN** it finds exactly one, enabled and with a click action

#### Scenario: Another app looks for Send while the chat works
- **WHEN** a chat works, there is text in its message box, and an accessibility service presses the button named "Send"
- **THEN** it finds exactly one, and the message is sent as Steer

#### Scenario: Message box shown as a picture
- **WHEN** Sessions shows the message box as a picture
- **THEN** it offers no button named "Send"
