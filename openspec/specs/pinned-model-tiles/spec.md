# pinned-model-tiles Specification

## Purpose

The pinned models at the top of the chat's model picker, and the icons that say who made a model and which service runs it.

## Requirements

### Requirement: Pinned models are tiles above search
The chat's model picker SHALL show the pinned models as tiles in three columns above search, most recently pinned first. Tapping a tile SHALL choose the model. The tiles SHALL scroll with the list while search stays visible.

#### Scenario: Opening the picker
- **WHEN** the owner opens the picker with six pinned models
- **THEN** two rows of three tiles stand above search, and the one in use is marked

#### Scenario: Searching
- **WHEN** the owner types in search
- **THEN** the tiles are gone, search keeps the keyboard, and they are back when the text is cleared

#### Scenario: Nothing pinned
- **WHEN** no listed model is pinned
- **THEN** search is at the top

### Requirement: Hold a tile to unpin
Holding a tile SHALL offer Unpin without choosing the model. Unpinning SHALL leave the model in the list and in use.

#### Scenario: Unpin
- **WHEN** the owner holds a tile and taps Unpin
- **THEN** the tile is gone and the sheet stays open

### Requirement: Maker first, service second
A model SHALL show its maker's icon. When another service serves it, that service's icon SHALL overlap the lower right corner at a smaller size. When the maker is unknown, the service's icon SHALL stand alone.

#### Scenario: One size
- **WHEN** a model without a service icon stands beside one with it
- **THEN** both logos have the same plate, at the same height in their tiles

#### Scenario: Through a router
- **WHEN** the model is `mistralai/mistral-5-flash` through OpenRouter
- **THEN** Mistral's icon is large and OpenRouter's small

#### Scenario: Local model
- **WHEN** the model is `qwen/qwen3.6-27b` in LM Studio
- **THEN** Qwen's icon is large and LM Studio's small

#### Scenario: From the maker
- **WHEN** the model is Claude through Anthropic
- **THEN** Anthropic's icon stands alone

#### Scenario: Screen reader
- **WHEN** a screen reader reaches a tile
- **THEN** it reads the model, the service and whether it is in use
