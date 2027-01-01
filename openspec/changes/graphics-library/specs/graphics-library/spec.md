## ADDED Requirements

### Requirement: He can say whether a graphic is good
Under a graphic of an answer the app SHALL offer a thumb up and a thumb down that take no more room than the line that is there, and SHALL let him add a few words without asking for them.

#### Scenario: One tap
- **WHEN** he taps a thumb
- **THEN** it is marked and kept, and one optional line opens below it

#### Scenario: He goes on
- **WHEN** he does not touch the line for six seconds
- **THEN** it closes, and the verdict stays

#### Scenario: Another mind
- **WHEN** he taps the other thumb, or the same one again
- **THEN** the verdict changes, or is taken back

#### Scenario: No connection
- **WHEN** the Mac cannot be reached
- **THEN** the thumb is not marked, and the line says that it was not saved

#### Scenario: Later
- **WHEN** he opens the chat on another day
- **THEN** his verdict still stands under the graphic

### Requirement: Verdicts are kept with their graphic
The Mac SHALL keep each judged graphic with its question, the verdict and his own words, in a private place, and SHALL remove it when he takes the verdict back.

#### Scenario: What is not his
- **WHEN** a design was made and passed over
- **THEN** it is not in the library

### Requirement: The next graphic learns from them
The designer of a page SHALL see pages he liked and pages he did not like, with his words, and SHALL see its own page as his phone shows it before he does.

#### Scenario: Both sides
- **WHEN** a page is designed
- **THEN** the examples hold liked and disliked ones, those of the same form first, drawn in his present theme

#### Scenario: A fault
- **WHEN** words lie on each other, are cut off, or a script fails
- **THEN** it is put right, or the page is left out

#### Scenario: Only what was checked
- **WHEN** the facts do not hold a number
- **THEN** the page does not show it

### Requirement: Charts come from ready parts
Values, times, costs and conditions SHALL be shown as a chart composed from the app's own parts, in the form that the field of the question already uses, without decoration.

#### Scenario: Several conditions over time
- **WHEN** an answer depends on several conditions hour by hour
- **THEN** the hours stand across, each condition has a row, and its colour says how good that hour is

#### Scenario: No room
- **WHEN** numbers do not fit their cells, such as on a narrow phone
- **THEN** stretches of the same quality become one block with their range

#### Scenario: Sources disagree
- **WHEN** the forecasts differ much
- **THEN** those hours are marked as uncertain

### Requirement: A drawn page is small
A drawn page SHALL carry one idea on one screen: at most 380 high at a width of 391, at most 30 words, at most one control and no closing note.

#### Scenario: A subject with many sides
- **WHEN** he asks how something works that has several parts and effects
- **THEN** the page shows the one that answers the question
- **AND** the others stand in the text of the answer

### Requirement: He watches the page being built
The page SHALL grow in the chat while it is written, and be finished about a minute after his question.

#### Scenario: While it is drawn
- **WHEN** the designer writes a page
- **THEN** each part appears as soon as it is written, from the ground to the labels
- **AND** what already stands does not jump or vanish

#### Scenario: A fault is found afterwards
- **WHEN** the finished page has a fault
- **THEN** it is put right in the page that stands there, without starting again

### Requirement: Cards in every chat can be judged
A comparison, chart, flow, sketch or free drawing in any chat SHALL have the two thumbs in its title line, without getting taller.

#### Scenario: A chart in a coding chat
- **WHEN** he taps a thumb on a chart
- **THEN** the verdict is kept, and the optional line opens under the card
- **AND** both are there again when he comes back to the chat

#### Scenario: A card that asks
- **WHEN** a card asks him something, reports progress or presents a plan
- **THEN** it has no thumbs

### Requirement: Chats that draw cards know his verdicts
A chat SHALL be told at its start what he liked and did not like about earlier cards, with his words, as a hint.

#### Scenario: The next chat
- **WHEN** he has said of a comparison that it has too many rows, and starts another chat
- **THEN** that chat knows it before it draws its first card

### Requirement: He watches a chart being written
A chart SHALL grow in the chat from its first values on, under the short answer, and the answer SHALL go on with the same chart.

#### Scenario: A chart is on its way
- **WHEN** Research writes a chart
- **THEN** the short answer appears as it is written, and then title, axis and values in their order
- **AND** nothing that stands vanishes or is drawn again

#### Scenario: The chart is put right
- **WHEN** Research looks at its chart and writes it again
- **THEN** the one that stands stays until the new one is complete, and is changed in its place
