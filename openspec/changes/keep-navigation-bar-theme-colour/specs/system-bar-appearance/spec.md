# Spec Delta

## Purpose

Keep the system bars visually part of the active Pi theme.

## ADDED Requirements

### Requirement: System bars follow the Pi theme
The status and navigation bars SHALL be transparent over Pi's page colour, without a platform contrast scrim, and their icons SHALL contrast with Pi's theme rather than the system's day/night mode. This SHALL hold after the window is folded, unfolded, rotated or resized.

#### Scenario: Unfolding in a cream theme
- **WHEN** Pi is open in a cream light theme with button navigation and the phone is unfolded
- **THEN** the navigation bar area shows the same page colour as the rest of the screen

#### Scenario: Pi theme differs from the system mode
- **WHEN** Pi uses a dark theme while the system is in light mode and the phone is rotated
- **THEN** the bar icons stay light
