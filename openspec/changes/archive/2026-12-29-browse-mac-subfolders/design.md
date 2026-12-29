## Context
A project ID maps to an exact working directory. Browsing must not select or create a session.
## Goals / Non-Goals
Any visible depth under the configured Code root. No root changes, phone permissions, Git init, recursive indexing, or arbitrary filesystem paths.
## Component inventory
Reuse WorkspaceExternalPicker's breadcrumbs, folder glyph, rows and New Folder dialog; WsSheet, WsChip, WsSectionHeader, WsCard, WsRow, WsHairline, WsNotice, PiPrimaryButton, PiDialog and the existing theme tokens. Compare against design/boards/mac-subfolders revision 3 on the cover.
## Decisions
Read one Mac level and counts; guard each action with expected root, validated components and real paths. Recheck selected relative paths on reopen. Remember nested selections outside the project, scoped to the Code root. Keep top-level repository scans and Scratch distinct. Reuse the existing start bar and workspace index. Loading, errors, cancel or stale replies cannot change the draft.
## Risks / Trade-offs
A missing location must not silently open its parent. Long paths scroll. Old Mac services may need an update; do not send a nested create to a root-only endpoint.
