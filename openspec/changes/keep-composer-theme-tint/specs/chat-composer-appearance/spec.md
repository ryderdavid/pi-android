# Spec Delta

## Purpose

Keep the chat composer visually part of the active theme.

## ADDED Requirements

### Requirement: Composer keeps the light theme's tint
In light themes, the chat composer SHALL use the same surface colour as the chat header capsule, and its unfocused top sheen SHALL be tinted with the page colour rather than pure white. This SHALL apply to both the expanded and the folded composer.

#### Scenario: Solarized Light
- **WHEN** the chat is shown in Solarized Light and the composer is not focused
- **THEN** the composer body matches the header capsule and its top sheen keeps a cream tint

#### Scenario: Dark theme
- **WHEN** the chat is shown in a dark theme
- **THEN** the composer looks the same as before this change
