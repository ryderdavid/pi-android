# Proposal

## Why

On the Fold8, Theme Studio shows the last editor setting but neither Cancel nor Save & Apply. Users can preview Solarized Dark but have no visible way to commit it, before any remote synchronization could even start.

## What Changes

- Keep Cancel and the applicable save action visible above system controls and the keyboard while the editor scrolls.
- Keep all controls reachable on the cover and inner displays, including at increased text size.
- Verify fixed, automatic dark-only and paired saves, plus cancellation, without changing how themes are stored.

## Capabilities

### New Capabilities

- `theme-studio`: Access to preview, cancellation and save actions in the Android theme editor.

### Modified Capabilities

None.

## Impact

Android Settings → Appearance → Theme Studio and regression tests only. No changes to the preset gallery, shared sheet contract, theme JSON, Mac daemon or remote protocol.
