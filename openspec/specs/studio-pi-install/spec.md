# studio-pi-install Specification

## Purpose

Which installation and which versions of Pi the Mac service uses, so that updating Pi on the Mac applies to new chats without a rollout.

## Requirements

### Requirement: The Mac service uses the installed Pi
The Mac service SHALL use the Pi version that Pi's native installer marks as current, and SHALL look it up each time it starts a chat.

#### Scenario: Pi was updated
- **WHEN** the owner runs `pi update` and then starts a chat
- **THEN** that chat uses the new version, without a restart of the service
- **AND** chats that were already open keep the version they started with

#### Scenario: Another installation is configured
- **WHEN** `piDir` is set in the configuration
- **THEN** the service uses that folder and not the native installation

#### Scenario: No Pi is found
- **WHEN** there is no native installation, or the configured folder has no Pi
- **THEN** the error says where the service looked

### Requirement: Supported versions
The Mac service SHALL accept Pi from 1.10.0 up to, but not including, 2.0.0, and SHALL refuse others with the version it found.

#### Scenario: Unsupported version
- **WHEN** the current Pi is 1.9.3 or 2.0.0
- **THEN** the service refuses it and names the version
