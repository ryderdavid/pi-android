# build-variants Specification

## Purpose

TBD - created by archiving change open-running-commands. Update Purpose after archive.

## Requirements

### Requirement: One APK variant
CI and releases SHALL build only the target-36 APK, and local builds SHALL use target 36 unless another target is named.

#### Scenario: Push to main
- **WHEN** CI runs for a push
- **THEN** it builds modern36 and no sideload28

### Requirement: Waiting for CI is visible
The repository SHALL provide a command that waits for a commit's CI run, prints each job when it finishes, and fails when the run fails.

#### Scenario: Job finishes
- **WHEN** a CI job completes during the wait
- **THEN** its name, result and duration are printed within one polling interval
