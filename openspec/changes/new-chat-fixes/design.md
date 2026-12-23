# Design

## Decisions

### D1. The engine's API knows when it was left
`HostEngineApi` belongs to one engine. `detachCurrentEngine` marks it as left; attaching it again clears the mark, since a parked connection is reused. While it is left, any answer or error ends the waiting coroutine with a `CancellationException`, which every caller already passes on silently. One place covers about 100 callers; a check after each `await` would be forgotten somewhere.

### D2. Commands still go out
The mark only affects what comes back. Messages do not use this class (`PiEngineSession.prompt`), so none can be lost by it.

### D3. A crash still speaks
An engine that dies on its own is not "left", so its errors are shown as before.

### D4. Deleting the open chat
That operation starts a new session first. If the owner leaves in between, the file is not deleted and the app says so.

### D5. The engine's folder
`engineWorkspace()` is the Mac session's `cwd` from its host state, or the phone's workspace for a session on the phone. With no known folder the unsaved row is left out until the state arrives, instead of being listed in the wrong place.
