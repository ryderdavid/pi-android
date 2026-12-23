# Proposal

## Why

After a fold, unfold or rotation, the navigation bar turns into a near-white strip that ignores Pi's theme. The owner reported it on the Fold8 in a cream theme.

`enableEdgeToEdge()` adds a hidden view that re-applies the styles of its first call on every configuration change. Pi's first call uses the defaults, which turn navigation-bar contrast enforcement on. `MainActivity` handles these configuration changes without being recreated, and its correction only runs when the theme changes, so the platform's 90% white scrim stays. The same path resets bar icon colours to the system's day/night mode.

## What Changes

- `MainActivity` configures its window directly instead of calling `enableEdgeToEdge()`, so nothing re-applies other styles later.
- Bars stay transparent over Pi's page colour, with icons matching Pi's theme.

## Capabilities

### New Capabilities

- `system-bar-appearance`: How the status and navigation bars follow the active theme.

### Modified Capabilities

None.

## Impact

`MainActivity.kt`, a small window helper and one instrumented test. No settings or protocol changes.
