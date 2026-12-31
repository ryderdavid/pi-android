## MODIFIED Requirements

### Requirement: One bar for the whole app
With an assistant, the app SHALL show Agents, Artifacts, Research, Feed and Coding on every page, and SHALL keep the place in each. Research SHALL be there only with a Mac that knows it. The keyboard and what fills the screen by itself MAY cover the bar.

#### Scenario: Change and come back
- **WHEN** the owner reads a coding chat, opens Feed and then Coding
- **THEN** he is in the same chat

#### Scenario: Tapped again
- **WHEN** the owner taps the tab that is open
- **THEN** it goes to its beginning: the assistant's chat, or the list of chats

#### Scenario: No assistant
- **WHEN** the app has no assistant and no Research
- **THEN** there is no bar, and Sessions opens as a panel over the chat

#### Scenario: A Mac from before Research
- **WHEN** the Mac does not know Research
- **THEN** the other tabs are there as before, and so is Scratch

## ADDED Requirements

### Requirement: The tabs stand at the side when unfolded
On a two-pane window that is wider than high, the tabs SHALL be a rail on the left, on every tab. On any other window they SHALL be at the bottom, in the middle, and no further apart than on the folded phone.

#### Scenario: Turned upright
- **WHEN** the owner turns the unfolded phone upright
- **THEN** the tabs are at the bottom and he is where he was
