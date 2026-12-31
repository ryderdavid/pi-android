# message-attachments Specification

## Purpose

What is attached to the next message, above every message box in the same way.

## Requirements

### Requirement: Attachments look the same above every message box
The Sessions bar, coding chats and the assistant's chat SHALL show attached images in one strip: squares that open a preview, each with a cross. From two attachments on, Clear SHALL stand at the lower right. Other files SHALL show their name and size.

#### Scenario: More than fit
- **WHEN** the images are wider than the space beside Clear
- **THEN** they scroll and fade out before Clear, which stays

#### Scenario: On its way to the assistant
- **WHEN** an image is being sent to the Mac
- **THEN** its square has a spinner, and one that failed says why and can be tapped to try again
