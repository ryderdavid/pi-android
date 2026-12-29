# message-block-select Specification

## Purpose

Which way of selecting a message's long-press sheet opens.

## Requirements

### Requirement: Blocks first
The long-press sheet of a message SHALL offer "Pick blocks", which opens the message split into its blocks, ready to tap, copy or quote. Free select SHALL stay available in the same view.

#### Scenario: One block of a reply
- **WHEN** the owner holds a reply, taps "Pick blocks", taps a block and then "Quote selected"
- **THEN** only that block is quoted in the message box

#### Scenario: A part of a sentence
- **WHEN** the owner switches to Free select
- **THEN** any range of the text can be selected as before
