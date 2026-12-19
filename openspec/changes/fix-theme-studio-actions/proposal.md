# Proposal

## Why

On the Fold8, Theme Studio shows the last editor setting but neither Cancel nor Save & Apply, so a previewed preset such as Solarized Dark cannot be committed. Even with the buttons, nothing tells the owner whether saving sets the theme outright or fills the Day or Night slot of Auto-Switch. And when the app runs on the Mac (Studio), applying a theme also writes its name into the Mac's Pi settings, although the theme file exists only on the phone.

## What Changes

- Keep Cancel and the applicable save action visible above system controls and the keyboard while the editor scrolls, on the cover and inner displays and at increased text size. The editor's settings area shrinks and scrolls to fit; the preview and the actions stay.
- Name the save action by its effect: "Save & Apply" when Auto-Switch is off, "Save as Night theme" or "Save as Day theme" when it is on (by the theme's brightness), "Save Pair & Apply" for a light and dark pair.
- When the app runs on the Mac, applying a theme changes the phone's appearance only: the theme setting is no longer sent to the Mac's Pi, so the Mac is never pointed at a theme it does not have.
- Verify fixed, automatic dark-only and paired saves, plus cancellation, without changing how themes are stored.

## Capabilities

### New Capabilities

- `theme-studio`: Access to preview, cancellation and save actions in the Android theme editor, and where a saved theme applies.

### Modified Capabilities

None.

## Impact

Android Settings → Appearance → Theme Studio (`ui/settings/PiThemeStudioSheet.kt`, `ui/settings/AppearanceScreen.kt`) and the settings sync for `theme` in Studio mode (`ui/PiSessionSettingsSync.kt`), plus tests. No changes to the preset gallery, the shared sheet, theme JSON, theme storage, the Mac daemon or the remote protocol. Local (on-device) mode still sends the theme to its own engine as before.
