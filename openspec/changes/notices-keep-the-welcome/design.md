# Design

## Decisions

### D1. What is conversation
`chatNotStarted(rows, working)`: true with only dates and notes. While Pi is at work beside a note, the list is shown as before, because the working card is drawn there. A chat without any row is unchanged.

### D2. Notes and project row share the space
The notes stand at the top, where the list shows them, so they do not move when the first message is sent. They may take what the project row leaves free, and scroll beyond that, newest in view. The welcome gets the rest and drops its pieces in its fixed order (welcome-never-squashed), the project row last. They keep the gap of the project row from the notes, or are left out.

### D3. Permissions
A permission card is drawn in the list only while the list is there (`ExtensionAsks.inConversation`). Beside the welcome it opens as it already does in an empty chat.

## Component inventory
Nothing new is drawn: `NoticeBlock`, `ChatEmptyWelcome`, `WelcomePieces`, `DraftProjectRow`.
