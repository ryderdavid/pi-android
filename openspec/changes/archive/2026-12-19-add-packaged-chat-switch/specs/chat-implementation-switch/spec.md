## Purpose

Lets the Mac daemon run Pi Studio's Chat either with its built-in extension or with the portable pi-chat package, without changing what the owner sees and without weakening any restriction.

## ADDED Requirements

### Requirement: Built-in Chat is the default
The daemon SHALL start Chat sessions with the built-in implementation unless its configuration selects the package.

#### Scenario: No setting
- **WHEN** the daemon configuration has no Chat implementation setting
- **THEN** a new Chat session loads the built-in Chat extension and not the package

### Requirement: The packaged Chat is selected by configuration
The daemon SHALL start Chat sessions with the host-only extension and the configured package directory when the package is selected.

#### Scenario: Package selected
- **WHEN** the configuration selects the package and names its directory
- **THEN** a new Chat session loads the host-only extension and that directory, and not the built-in extension

#### Scenario: Package selected without a directory
- **WHEN** the configuration selects the package but the directory is missing or has no package manifest
- **THEN** the Chat session does not start and the reason is reported

### Requirement: Chat behaviour is never loaded twice
The daemon SHALL refuse to start a Chat session whose configuration would register Chat behaviour twice.

#### Scenario: Package also installed in the agent settings
- **WHEN** an open Chat session would load a pi-chat package from the agent settings in addition to the selected implementation
- **THEN** the session does not start and the reason is reported

### Requirement: Restrictions do not depend on the package
Read-only blocking and the confirmation gate SHALL behave the same whether the package is absent, present, or declares a different mode than the session.

#### Scenario: Package absent
- **WHEN** a read-only Chat session runs the host-only extension without the package
- **THEN** every tool call other than the search tool is blocked

#### Scenario: Package declares open mode in a read-only session
- **WHEN** a read-only session loads a package that claims open mode and offers another tool
- **THEN** calls to that tool are blocked as read-only

#### Scenario: Confirmation in open Chat
- **WHEN** an open Chat session under the packaged path calls a tool on the confirm list and the owner declines
- **THEN** the call is blocked, as under the built-in path
