# Design

## Context

AndroidX Activity 1.13 keeps the first `enableEdgeToEdge()` call's styles in a view's `onConfigurationChanged`. Later calls do not replace them. `SystemBarStyle.auto` always enables contrast enforcement on API 29+.

## Decisions

- **D1: Own window setup.** `applyPiSystemBars(window, dark)` sets edge-to-edge layout, transparent bars, contrast enforcement off, cutout mode and icon colours. It leaves no listener behind. Re-applying after each configuration change was rejected because it would race the AndroidX view.
- **D2: Icon colours last.** Setting the navigation bar colour clears the light-navigation flag, so icon colours are set after it.
- **D3: Transparent on every API level.** The scrims used on API 28 and below are dropped. minSdk 26 supports dark navigation icons, so the page colour is enough.

## Risks

- Before the theme loads, icon colours follow the system mode, as before.
