## Context
Studio repo IDs represent direct children, not arbitrary paths.
## Goals / Non-Goals
Pick live folders and create one level only. No Git initialization, root changes or device picker.
## Decisions
Read root and repositories together. Require the same root for exclusive mkdir. Reuse workspace IDs and the start bar draft; update StudioProjects even without history.
## Component inventory
PiQuietPill, PiMenu, PiMenuItem, PiDialog, PiDialogTitle/Body/Actions, PiTextField and PiTheme.
## Integration checks
Exercise the actual installed Pi; require a reported version, not a particular release.
## Risks / Trade-offs
A stale root or collision needs a refresh. Older daemons lack creation.
