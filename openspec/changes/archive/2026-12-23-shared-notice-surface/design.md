## Context
`WorkspaceSnackBar` fills with `cardBg`; `ExtensionSnack` with `surfaceContainerHigh` plus accent. `FloatingTopCapsule` draws the header pills with `surfaceContainerHigh`, `piFloatingCapsuleShadow` and `piCeramicSurface`.

## Decisions
- The header pill's recipe moves from `FloatingTopCapsule` into `Modifier.piFloatingCapsule`, which the pills and the notice both call, so they cannot drift apart. The pills look the same as before.
- One `PiNoticeBar` replaces both notice bodies. Callers keep their own placement, timing and gestures.
- Existing tokens only: `surfaceContainerHigh`, `infoBg`, `toolErrorBg`, `accent`, `warning`, `error`, `PiShapes.snackbar`.
- "Accent" means a lighter raised surface with accent details, not a solid accent fill, which would compete with the plus button.
