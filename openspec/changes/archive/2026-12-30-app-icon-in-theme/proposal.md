## Why

The owner made an app icon with an octopus, "Octo-Agents", and wants to choose it in the settings. It should look like the app's own buttons and follow the interface theme (30 December 2026). He signed off the board `made-right` revision 8, screens `icon` and `icons`, with the glowing octopus at night.

## What Changes

- Settings, Appearance has a section "App Icon" under the themes: Pi, or Octo-Agents.
- Octo-Agents is drawn with the surface, edge and shadow of the app's buttons in the colours of the theme. By day a light octopus stands on the accent colour; at night an octopus in the accent colour glows on the dark button.
- The home screen follows when the owner leaves the app.
- The app is called OctoAgents (the owner, 30 December 2026). Its ID, its signature and everything under the hood stay, so it installs over the one that is there.

## Capabilities

### New Capabilities
- `app-icon`: which icon the app has, and how it follows the theme.

## Impact

- `AndroidManifest.xml`: the place on the home screen moves from `MainActivity` to aliases, one for each icon
- `tools/octo-icon.mjs` writes the icons of the 13 built-in pairs of themes
- `AppearanceScreen.kt`, `PiSettingsRegistry.kt`, `StudioEmblem.kt`, `BootScreen.kt`
