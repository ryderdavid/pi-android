# theme-studio Specification

## Purpose
Let the owner preview a theme in Theme Studio and always reach Cancel and the save action, knowing whether saving applies the theme now or fills the Day or Night slot of Auto-Switch.

## Requirements

### Requirement: Actions always reachable
Theme Studio SHALL keep Cancel and the save action visible at the bottom of the sheet, above system navigation and the keyboard, on every supported display and text size. When the editor does not fit, its settings area SHALL scroll while the preview and actions stay in place.

#### Scenario: Short display
- **WHEN** Theme Studio opens on the Fold8 cover display
- **THEN** Cancel and the save action are visible without scrolling, and the presets and editor settings scroll above them

#### Scenario: Large text and keyboard
- **WHEN** the device text size is increased and the theme name field has the keyboard open
- **THEN** the actions remain visible above the keyboard and the name field can still be edited

### Requirement: Save names its effect
The save action SHALL say where the theme applies: "Save & Apply" when Auto-Switch is off; "Save as Night theme" for a dark theme or "Save as Day theme" for a light theme when Auto-Switch is on; "Save Pair & Apply" when saving a light and dark pair.

#### Scenario: Fixed dark theme
- **WHEN** Auto-Switch is off and the owner previews Solarized Dark and taps Save & Apply
- **THEN** the theme is saved and the app switches to it immediately, regardless of the system's light or dark mode

#### Scenario: Automatic night theme
- **WHEN** Auto-Switch is on and the owner previews Solarized Dark
- **THEN** the action reads "Save as Night theme", saving binds it to the Night slot, and the Day slot is unchanged

#### Scenario: Cancel
- **WHEN** the owner previews a preset and taps Cancel
- **THEN** no theme file or setting changes and the app keeps its previous theme

### Requirement: The phone's theme stays on the phone
When the app runs on the Mac, applying a theme SHALL change only the phone's appearance. The theme setting MUST NOT be sent to the Mac's Pi. On-device mode SHALL keep sending it to its own engine.

#### Scenario: Studio mode
- **WHEN** the app is connected to the Mac and the owner applies a theme saved on the phone
- **THEN** the app shows the theme, and the Mac's Pi settings keep their own theme

#### Scenario: On-device mode
- **WHEN** the engine runs on the phone and the owner applies a theme
- **THEN** the engine's theme setting is updated as before
