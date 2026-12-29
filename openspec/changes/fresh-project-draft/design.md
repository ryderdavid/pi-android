# Design

## Context
The welcome dialog reconnects by workspace rather than starting fresh. Switching to another project's live process is not the same as opening a new chat in that project.

## Goals / Non-Goals
Keep Pi's existing appearance, local mode and explicit resume paths. No new server permissions, filesystem writes or SDK protocol.

## Component inventory
| Element | Shared parts |
| --- | --- |
| Project and branch | StudioWelcomeFolder, PiCardGroupRow, PiType.rowTitle/caption, PiIcon, PiTheme.palette |
| Separate clear action | PiIconSquareButton, PiIcons.Close |
| Project list and folder browser | PiSheet, PiCardGroupRow, PiSheetChrome, PiSearchField, PiIcons, PiType, PiSpinner |
| Focus and top bar | ChatComposer focusRevision, PiComposerShell, ChatTopBar, WelcomePieces |

## Decisions
Use FreshChat for instant blank presentation, including pre-attach. Retain SDK session.new for idle attached sessions. Route project changes and busy chats through openFreshStudioSession with an explicit fresh session identity; never send to another process. Scratch means no project. Only the latest selection may settle. Preserve composer text and attachments. Use the current project, pinned and previously used projects as known; Add folder lists existing permitted Studio folders, not an arbitrary filesystem path. Keep target settings separately.

## Risks / Trade-offs
A pending open may be superseded; generation and identity checks must guard completion. If a project cannot open, return unsent input and show an error, never silently send elsewhere. Keep the folder row usable at small heights.
