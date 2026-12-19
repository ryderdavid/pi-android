## ADDED Requirements

### Requirement: Open Chat resource reload
The daemon SHALL forward `session.reload` without client-supplied arguments in Open Chat and retain the current session. Reload SHALL NOT grant additional configuration or credential management commands.

#### Scenario: Discover a newly configured MCP server
- **WHEN** an idle Open Chat session reloads after a direct MCP server is configured
- **THEN** the SDK makes the server's tools available after connection without changing the session ID or restarting the daemon
- **AND** the SDK's `/mcp login` command remains available while direct `mcp.login` requests remain denied

#### Scenario: Preserve read-only Chat restrictions
- **WHEN** a read-only Chat session requests `session.reload`
- **THEN** the daemon responds with `DENIED` without forwarding the request
