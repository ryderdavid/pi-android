## ADDED Requirements

### Requirement: Compact Pinned sessions section at the top of the drawer
When one or more listed sessions are pinned and the drawer is not showing flat search results, the Sessions drawer SHALL render a collapsible **Pinned** section at the very top of the list (above Scratch and project folders). When no listed sessions are pinned, the Pinned section SHALL NOT be rendered.

#### Scenario: Pinned sessions appear above Scratch
- **WHEN** the owner has pinned sessions from `pi-android` and `VoiceBar` and opens the Sessions drawer
- **THEN** a `Pinned · 2` section appears at the very top above `Scratch` and the current project, listing both sessions in pin order (most recently pinned first)

#### Scenario: No pinned sessions
- **WHEN** the owner has zero pinned sessions and opens the Sessions drawer
- **THEN** no Pinned header or empty placeholder is shown, and the list begins directly with `Scratch`

#### Scenario: Collapsing Pinned
- **WHEN** the owner taps the `Pinned · N` header
- **THEN** the pinned rows fold away while keeping the header visible, and tapping it again unfolds them

### Requirement: Narrower single-row pinned items with useful chips and no left accent bar
Each row in the Pinned section SHALL use a compact single-row grouped layout with hairline dividers and no left vertical accent bar, displaying the session title alongside inline project and live/active status chips and a dedicated trailing unpin control.

#### Scenario: Active and replying chips
- **WHEN** a pinned session is currently open on screen, or a Mac Studio session is actively running a turn in the background
- **THEN** the open session displays an active dot, subtle row tint, and `Active` chip (without a left vertical bar), and a running background session displays a `Replying` chip alongside its project chip

#### Scenario: Opening a pinned session
- **WHEN** the owner taps a pinned row
- **THEN** the app opens that session in its own workspace using the normal session-opening route and navigates to Chat

#### Scenario: One-tap unpin
- **WHEN** the owner taps the trailing unpin button on a pinned row
- **THEN** the session is immediately unpinned without opening it or switching workspaces

### Requirement: Pinning persists across app restarts
Pinning or unpinning a session SHALL be available from the session action sheet (`…` or long-press) and SHALL persist locally across app restarts. Deleting a pinned session SHALL also remove its pin entry.

#### Scenario: Pin from action sheet and restart
- **WHEN** the owner opens `…` on a session card, taps `Pin to top`, and later restarts the app
- **THEN** the session still appears in the `Pinned` section at the top of the Sessions drawer
