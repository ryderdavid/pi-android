## ADDED Requirements

### Requirement: Sign-off card
The app SHALL draw a checklist on which each item can be marked as working or as a problem, with a note for a problem. The button SHALL say what sending will do with the current marks. Items without a mark MUST be sent as waiting, never as working or as problems.

#### Scenario: Mixed answers
- **WHEN** the owner marks three items as working and one as a problem with a note
- **THEN** the button says that three are closed and one is fixed, and sending delivers the marks and the note

#### Scenario: Leaving to try something
- **WHEN** the owner marks two items, uses another app and comes back, also after Android ended the app
- **THEN** both marks and any note are still there

#### Scenario: Nothing marked
- **WHEN** no item is marked
- **THEN** the card can't be sent

#### Scenario: Already sent
- **WHEN** the card was sent
- **THEN** it shows what was answered and can't be sent again

#### Scenario: Large text and TalkBack
- **WHEN** the text size is at its largest or TalkBack is on
- **THEN** every label can be read in full, and each mark names its item and its state
