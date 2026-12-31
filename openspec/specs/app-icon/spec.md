# app-icon Specification

## Purpose
Which icon and name the app has on the home screen, and how the icon follows the interface theme.

## Requirements

### Requirement: The owner chooses the app icon
Settings, Appearance SHALL offer Pi and Octo-Agents as the app icon. Pi SHALL be the default.

#### Scenario: Choosing the octopus
- **WHEN** the owner chooses Octo-Agents and leaves the app
- **THEN** the home screen shows the octopus in the colours of his theme, at the place where the icon was

### Requirement: The octopus follows the theme
With Octo-Agents, the icon SHALL follow the theme that is on when the app is left. A theme without an icon of its own SHALL get the nearest one of the same brightness.

#### Scenario: Night
- **WHEN** the app is left in Solarized Dark
- **THEN** the icon is the glowing octopus in the accent colour of Solarized Dark

#### Scenario: Nothing to do
- **WHEN** the app is left and the icon is right already
- **THEN** no component is switched

### Requirement: The app goes on
Switching the icon SHALL NOT close the app, end a turn or break notifications, shares and shortcuts.

#### Scenario: While Pi works
- **WHEN** the owner leaves the app during a turn and the icon changes
- **THEN** the turn goes on, and the new icon opens the same chat

### Requirement: The app is called OctoAgents
The phone SHALL show the app as "OctoAgents". Its application ID SHALL stay `pi.mac`.

#### Scenario: An update
- **WHEN** this version is installed over an earlier one
- **THEN** the name changes, and chats and settings are still there
