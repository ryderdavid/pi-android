# chat-compaction Specification

## Purpose

Show live compaction progress once, next to Abort, while keeping the outcome in chat history.

## Requirements

### Requirement: Single live progress indicator
Chat SHALL show only the dock progress and Abort while compacting and retain terminal transcript details.

#### Scenario: Manual or automatic start
- **WHEN** compaction runs
- **THEN** the dock shows progress with Abort and no running transcript row occupies space

#### Scenario: Terminal outcome
- **WHEN** compaction succeeds, fails or is aborted
- **THEN** the corresponding history card remains with its existing details
