## ADDED Requirements

### Requirement: Extensions from a list
The assistant SHALL load exactly the extensions that the owner's list names with an exact version, both those written for Pi Durable and, through an adapter, ordinary Pi extensions.

#### Scenario: Ordinary Pi extension
- **WHEN** `pi-web-access` is in the list
- **THEN** the assistant can search and read web pages with it, also after a restart

#### Scenario: Not in the list
- **WHEN** an extension is installed on the machine but not in the list
- **THEN** it is not loaded

#### Scenario: Extension does not load
- **WHEN** an extension in the list fails to load
- **THEN** the assistant starts without it and the failure is reported by name

### Requirement: An extension can hold a tool
An extension SHALL be able to refuse a tool or hold it until the owner answers, also for tools called by helpers and scripts.

#### Scenario: Held over a restart
- **WHEN** a tool waits for the owner and the assistant restarts
- **THEN** it still waits, and the owner's answer afterwards is followed once

### Requirement: Works without the patches
The chat, scheduled work and the MCP tools SHALL work when no extension is loaded.

#### Scenario: Adapter breaks with an update
- **WHEN** the adapter does not work with a new version
- **THEN** the list can be emptied and the assistant runs on
