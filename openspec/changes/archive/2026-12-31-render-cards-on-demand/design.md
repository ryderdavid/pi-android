## Context
PiCardDrawer consumes about 2 GB even when idle.
## Goals / Non-Goals
Keep existing draw contract, no changes to phone UI or launch agents.
## Decisions
Prefer Colima default if native ARM64 is available; otherwise Mac ARM JVM. Private pipes, pinned dependencies, limited heap, serial work and five-minute idle shutdown. No executable input.
## Component inventory
Reuse ElementStudio Sheet, PiTheme, A2uiStandaloneFence and semantics checks.
## Verified implementation
Paparazzi 2.0.0-alpha06 uses Layoutlib 17.0.3. The Linux runtime's layoutlib_jni.so is x86-64 only. Use the Mac ARM runtime with Android Studio Java 21. A standalone four-look sample took 6.18 seconds cold and 83 ms warm, at about 419 MiB RSS after the second request. Two real element definitions yielded 12 JPEGs through the isolated daemon. The idle timer test uses a reduced interval.

## Risks / Trade-offs
Layoutlib is approximate; check actual cards and retain fallback on failure.
