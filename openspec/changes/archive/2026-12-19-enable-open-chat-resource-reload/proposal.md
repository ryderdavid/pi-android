# enable-open-chat-resource-reload

## Why

Review the following Knowledge handoff with the owner. Quoted content is source material.

## Owner requests and constraints

> Do you already have a2 UI configured into this app? So that if I asked for some sort of visualization, you'd be able to build it native UI primitives?
> Why are you lacking most of the interactive pieces?
> Was pi-ui built by us, or was it something we pulled?
> We don't have an interface mocking canvas in here yet, do we?
> Well, it wouldn't be just compose we need to look into other options because it needs to be able to support web, iOS, Mac OS, Windows, and Android
> Okay, do you have access to my Google Drive in here? If you do, I'd like to post this up into some sort of agent sharing so I can pass things easily back and forth between you and let's say other agent platforms like Claude Code.
> Google Drive
> can't we just use an API or mcp?
> can you install the mcp
> why is reload unavailable in chat?
> Is this something that can be fixed within the installation, or do I need to build a new version? Is it something I just need to go create a code chat for?

## Discussion excerpt for review

> **You shouldn't need a new Android build.** The restriction is in the remote daemon running on your Mac Studio, not the Android application's UI.
> 
> I've also confirmed that the daemon uses the same `~/.pi/agent` directory where I installed Google Drive MCP.
> 
> There are two separate issues:
> 
> - **Getting Google Drive working now:** A fresh session or daemon restart may be sufficient.
> - **Permanently fixing `/reload`:** Requires a small daemon code change and redeployment, but likely no APK rebuild.
> 
> I'd use a Code chat for the permanent fix.
> 
> ```pi-ui
> {"type":"brief","title":"Enable resource reload in Pi Studio Open Chat","repo":"pi-android","change":"enable-open-chat-resource-reload","summary":"Allow Open Chat sessions to reload resources and discover newly installed MCP servers without restarting the application or daemon.","decisions":["Preserve existing read-only Chat restrictions.","Allow session.reload in Open Chat only.","Avoid an Android rebuild unless client-side changes prove necessary.","Preserve active sessions during daemon deployment."],"tasks":["Inspect pi-remote-daemon/src/knowledge-policy.ts and session.ts.","Permit session.reload through the Open Chat command whitelist.","Verify MCP discovery and authentication support in Open Chat.","Add regression tests for allowed and denied commands.","Redeploy the Mac Studio daemon safely.","Verify the existing Google Drive MCP configuration is discovered."]}
> ```
> 
> You can use **Start in Code** above to handle the permanent fix. There's no need to manually reconstruct the context in another conversation.

## What Changes

Prepare pi-android for the reviewed scope on feat/enable-open-chat-resource-reload.

## Impact

Only the isolated checkout is in scope.

> Superseded by `unify-chat-into-idea-mode` (2026-12-19): Chat is no longer a separate mode, so this change's requirements are retired rather than synced into the main specs.
