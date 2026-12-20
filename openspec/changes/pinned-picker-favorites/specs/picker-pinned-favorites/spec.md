## ADDED Requirements

### Requirement: Persistent pinned models
The app SHALL persist pinned model keys in `PinnedModelsStore` across app restarts, ordered most recently pinned first, with deterministic deduplication and a cap of 24 entries.

#### Scenario: Pin and unpin a model
- **WHEN** the owner taps the pin button on a model in either the Chat model picker or the Models screen picker
- **THEN** the model is toggled in `PinnedModelsStore`, immediately appears in (or disappears from) the `Pinned` section at the top of the list without closing the sheet, and persists across restarts

#### Scenario: Pinned section visibility while searching
- **WHEN** the owner enters a search query in a model picker
- **THEN** the top `Pinned` section is hidden so matching models are shown cleanly without duplicates, while each matching row still reflects its pinned state and supports toggling pin

### Requirement: Persistent pinned project folders
The app SHALL persist pinned project folder keys in `PinnedFoldersStore` across app restarts, ordered most recently pinned first, supporting both Mac Studio workspaces and on-device project workspaces.

#### Scenario: Pin and unpin a Studio project folder
- **WHEN** the owner taps the pin button on a folder in `StudioTargetDialog`, `StudioMoveSheet`, or `RepositoryPicker`
- **THEN** the folder is toggled in `PinnedFoldersStore`, appears in the `Pinned` section at the top when not filtering without switching folders or closing the picker, and stays synchronized across all Studio folder pickers

#### Scenario: Pinned folders on the empty-chat welcome screen
- **WHEN** the owner has pinned Studio project folders and opens an empty chat with Idea mode off
- **THEN** pinned folders (excluding the active workspace) appear ahead of recent folders in the quick-switch chips with a pin icon

#### Scenario: Pin and unpin an on-device project
- **WHEN** the owner taps the pin button on an on-device project in `WorkspaceRootSheet`
- **THEN** the project is toggled in `PinnedFoldersStore` and appears in a `Pinned` section below `Current` when not searching
