## Context
Approved design/boards/coding-recent revision 2 a/recent, away, narrow and empty. Retain current Research tab and unfolded rail.
## Component inventory
PiTabBar/TabOf and PiTabRail, PiMenuPanel and PiMenuRow, PiType.body and label, PiIcon, PiSpacing, PiTheme. Reuse popup positioning, motion, selection tint and scroll fades.
## Decisions
Only compose session data while open. Sort unfiltered active drawer groups by last activity, deduplicate and take five. Reuse drawer routing and archive partition. Do not reset search, duplicate session state, or handle taps via long press.
## Risks
Project switches must resolve the same workspace as Sessions. Compare shared popup and tab at normal and narrow widths.
