# card-preview-worker Specification

## Purpose

Preview assistant cards with the app’s Compose components on the Mac without keeping an Android emulator running or requiring a connected phone.

## Requirements

### Requirement: Local card previews
The daemon SHALL draw valid assistant cards on demand through a bounded ARM64 Paparazzi worker when configured, with existing fallback on failure.

#### Scenario: First preview
- **WHEN** a valid request arrives with no worker
- **THEN** start a local worker and return the requested Compose pictures and faults

#### Scenario: Quiet period
- **WHEN** the worker has no work for five minutes
- **THEN** stop it without starting an emulator
