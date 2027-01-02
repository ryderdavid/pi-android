## ADDED Requirements

### Requirement: The list has a floating header
The title of Research SHALL stand in the same floating pill as that of Feed, with search beside it, and the list SHALL pass behind it to the top of the screen. While questions are being looked up the pill SHALL say how many.

#### Scenario: Scrolled
- **WHEN** the owner scrolls the list
- **THEN** it passes behind the pill and fades as a chat does, and the dots of the paper stand still

### Requirement: New answers are counted
The pill SHALL show how many answers the owner has not opened, and the row of each SHALL carry a dot. An answer is opened when its question is on the screen after the answer has ended. At none the icon of Research SHALL stand there.

#### Scenario: An answer comes while he is elsewhere
- **WHEN** a question is answered while the list is open
- **THEN** the number goes up and its row has a dot, until he opens it

#### Scenario: He watched it come
- **WHEN** the question is open while its answer ends
- **THEN** it does not count, also when he leaves at once

#### Scenario: Renamed
- **WHEN** he renames a question that he has read
- **THEN** it does not count as new

#### Scenario: The first start with this version
- **WHEN** the app counts for the first time
- **THEN** no answer that is there already counts
