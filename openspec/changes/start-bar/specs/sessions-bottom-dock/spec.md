## ADDED Requirements

### Requirement: The start bar is a small composer
At rest the bar below the list SHALL read as a phrase that ends in the project's name, and tapping the name SHALL offer the other projects. Tapped elsewhere it SHALL open with model and effort, Idea mode, the project, attachments and Send. What is chosen and attached there SHALL apply to the new chat only.

#### Scenario: With a file
- **WHEN** the owner attaches a photo and a file, chooses an effort and sends
- **THEN** the new chat has that effort and one message with both, and the chat that was open before is unchanged

### Requirement: The start bar becomes the composer
On Send the bar SHALL move to the place of the chat's composer while the project closes up into the context ring. With animations turned off the chat SHALL open at once.

#### Scenario: Send
- **WHEN** the owner sends
- **THEN** no moment shows two bars or none
