# assistant-notes Specification

## Purpose

How the owner's assistant reads a note that a search found.

## Requirements

### Requirement: A found note can be opened
The assistant SHALL be able to read a Markdown page of the vault by the address his search returned, and nothing outside the vault.

#### Scenario: Open
- **WHEN** he opens a found page
- **THEN** he gets its text, marked as data

#### Scenario: Outside
- **WHEN** the address leads out of the vault, also through a link
- **THEN** it is refused
