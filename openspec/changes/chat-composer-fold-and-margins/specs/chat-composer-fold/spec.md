## ADDED Requirements

### Requirement: Compose bubble folds to a single row on user scroll
When the user scrolls the chat transcript while the soft keyboard is hidden and no composer autocomplete palette is open, the compose bubble SHALL fold smoothly into a single-row compact capsule to free vertical reading space. Programmatic scroll updates (such as streaming tail-follow or viewport height compensation) MUST NOT fold the compose bubble.

#### Scenario: Fold on manual transcript scroll
- **WHEN** the compose bubble is expanded, the keyboard is closed, and the user scrolls the transcript past the fold threshold
- **THEN** the compose bubble folds into a single-row capsule showing a single-line placeholder (or ellipsized draft preview if a draft exists)

#### Scenario: Programmatic streaming scroll does not fold
- **WHEN** an assistant reply is streaming and tail-follow automatically scrolls the transcript
- **THEN** the compose bubble remains in its current expanded or folded state without auto-folding

#### Scenario: Active typing stays expanded
- **WHEN** the soft keyboard is visible or an autocomplete palette (`/` or `@`) is open
- **THEN** scrolling does not fold the compose bubble

### Requirement: Folded compose bubble re-expands on tap or compose actions
Tapping the folded compose bubble SHALL re-expand it to the full multi-row composer. Explicit compose actions (such as quoting a message, editing/forking a message, tapping a starter chip, receiving a pending draft, or opening an empty session) SHALL also ensure the composer is expanded.

#### Scenario: Tap folded bar to expand
- **WHEN** the compose bubble is folded to one row and the user taps it
- **THEN** the full compose bubble smoothly re-expands, immediately focuses the text input with an active cursor, opens the soft keyboard, and keeps any existing draft and attachments intact

#### Scenario: Stop remains accessible while streaming
- **WHEN** a turn is streaming and the compose bubble is folded
- **THEN** the single-row bar keeps a tappable Stop control on the trailing edge while tapping the rest of the bar re-expands the full composer

#### Scenario: Draft and attachments preserved across fold
- **WHEN** the user has typed draft text or staged attachments, dismisses the keyboard, scrolls so the bubble folds, and later taps to re-expand
- **THEN** the folded row previews the draft (and attachment count if present), and re-expanding restores the exact draft text, cursor, and attachments

#### Scenario: Empty or new session starts expanded
- **WHEN** the user starts a new session or opens an empty session
- **THEN** the compose bubble is expanded
