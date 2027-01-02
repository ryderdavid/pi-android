# Pi Studio on macOS and Android

The Android app contains Pi SDK 1.10.0. The Mac service uses the Pi installed on the Mac (1.10 or newer, below 2.0). Both use Node 24 and the upstream SDK host. Studio runs tools with the logged-in macOS account’s access. Pair only trusted devices. Workspace selection sets the working directory and confines file-browser requests. A terminal or coding agent can access other resources available to the Mac account.

## Mac Studio

The current Mac Studio uses tailnet HTTPS 8455 and loopback 4174. An existing paired device keeps the same address and token after the build 24 upgrade. The first-install example below uses 4173. Always use the configured port.

Install Pi with its native installer. The service reads `~/.pi/agent/install/current-version` each time it starts a chat, so `pi update` applies to new chats without a restart. To use another installation, set `piDir` in the service's configuration. Configure provider access through Pi. The existing Pi agent directory is shared with the daemon. Leave existing sessions, services and Tailscale routes in place.

From the project root, install the daemon dependencies and run its isolated tests.

```sh
cd pi-remote-daemon
node --version
npm ci --ignore-scripts
chmod u+x node_modules/node-pty/prebuilds/darwin-arm64/spawn-helper
npm run check
npm test
```

For a **first install**, run the following commands from that same directory.

```sh
npm run setup
bash scripts/install-agent.sh
node scripts/probe.ts
tailscale serve status
```

Setup creates ~/.config/pi-remote-daemon/config.json with mode 0600, using ~/Code and ~/.pi/knowledge by default. It refuses to replace an existing config. The LaunchAgent references the directory `install-agent.sh` runs from and the absolute Node binary. On this Studio, run it from a release (see [Deploy the daemon from a release](#deploy-the-daemon-from-a-release)), not from a working checkout. Verify the HTTPS port is unused before adding a new Serve listener. This Studio already has port 8455 configured.

```sh
tailscale serve --bg --https=8455 http://127.0.0.1:4173
tailscale serve status
```

Keep the listener on loopback, never enable Funnel, and restrict the route to trusted devices in tailnet access controls. Optional allowedTailscaleUsers further restricts the identity header supplied by Serve. The local probe expects the default empty identity list. With the identity restriction active, run the probe against the tailnet HTTPS origin instead. The probe checks unauthenticated rejection, authenticated SDK health and WSS upgrade without spawning a session.

## Android

Use JDK 17, SDK 37.1, NDK 28.2.13676358 and the Gradle wrapper. Set ANDROID_HOME to the local SDK and put Node 24 on PATH. From the repository root stage the unmodified [v0.4.3 sideload28 APK](https://github.com/heikeyangle-code/pi-android/releases/tag/v0.4.3) payloads. The script verifies the complete APK and rejects conflicting runtime files.

```sh
python3 tools/stage-sideload28.py /path/to/upstream-sideload28.apk
./gradlew :app:assembleDebug :app:testDebugUnitTest :protocol:test :remote-transport:test \
  -Ppi.targetSdk=28 -Dorg.gradle.workers.max=4 \
  -Dorg.gradle.jvmargs="-Xmx6g -XX:MaxMetaspaceSize=1024m -XX:+UseG1GC -Dfile.encoding=UTF-8" \
  -Pkotlin.compiler.execution.strategy=in-process -Pkotlin.incremental=true
```

The fork installs as **Pi Studio** (pi.mac), alongside app.pi. The six-character ID keeps native Termux relocation byte-compatible. Debug and private release builds require different signing identities. Keep the debug build on a dedicated test device. Use a stable private keystore for release and never distribute the repository’s shared key as a pairing identity.

1. Connect the device to the same tailnet. In Pi Studio, choose **Connect to Mac Studio** in setup or Settings.
2. Enter the Studio URL including port 8455. Use your password manager to transfer the pairing token to the masked field on the trusted device. Keep it out of logs, shell arguments, screenshots and chat.
3. Choose **Connect and open Scratch** to start without selecting a project. For a project, use **Choose a folder**. This sets where Pi starts on your Mac. For example, choosing pi-android opens ~/Code/pi-android. Nothing is copied to the phone. The selection persists across restarts. Check the Mac Studio header before working.
4. In Project & Files, open the target selector to switch workspace or choose **Use local device**. Finish any active turn first. Settings → Engine & Runtime controls the independent Ubuntu and native Termux installations. Ubuntu ships in the APK. Termux requires a network connection for first install.
5. Verify the execution target with `!uname -s`. The Mac returns Darwin and local execution returns Linux. Android saves the paired profile using a Keystore key and retains a session reference per endpoint and workspace.

## Signing a release on the Mac

The first private build uses `bash tools/build-studio-release.sh --init`. This Studio already has a signing identity. On subsequent builds run `bash tools/build-studio-release.sh`. Keep the private signing directory ~/.config/pi-studio-signing owner-only and back it up securely outside source control. Losing the key prevents in-place upgrades. Each build creates a temporary PKCS#12 for Gradle, verifies the signer fingerprint, package ID, target SDK, runtime payloads and native terminal helper, then removes the temporary keystore. The signed output is app/build/outputs/apk/release/app-release.apk.

The in-app upstream update channel is for the original package. Install only builds signed with this fork's private identity. Do not replace the existing app.pi install or copy its private settings.

## Recovery and operations

An ordinary disconnect reconnects with the last received envelope sequence. If the history window expires, the client requests an SDK snapshot. An Android process restart uses the saved session reference and a fresh snapshot. If the daemon has restarted, Pi can reopen recent persisted history. Unsaved running turns do not survive termination of the daemon.

Use `launchctl print gui/$(id -u)/com.pi.remote-daemon` to check service status. Review the private daemon directory’s stderr.log locally if the process exits. Never paste its contents without checking for private data. To stop only this service, allow active turns to finish and then use `launchctl bootout gui/$(id -u)/com.pi.remote-daemon`. Disable only its HTTPS port with `tailscale serve --https=8455 off` after confirming ownership. Never reset the Serve configuration.

The opt-in StudioStreamTest uses a real provider and creates a new test conversation. Run only on a dedicated paired emulator with the pi-android workspace selected. It drops its own socket, checks SDK sequence continuity and verifies steering and follow-up exactly once.

```sh
./gradlew :app:assembleDebugAndroidTest
adb -s "$TEST_SERIAL" install -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb -s "$TEST_SERIAL" shell am instrument -w -e liveStudio yes \
  -e class app.pi.studio.StudioStreamTest pi.mac.test/androidx.test.runner.AndroidJUnitRunner
```

### Build 24 rolling upgrade

The Mac originally served Studio on 4173. The current private configuration specifies 4174. Only the upstream destination of the existing tailnet 8455 listener changed. Preserve all other Serve routes. The prior configuration backup in ~/.config/pi-remote-daemon/config.before24.json contains pairing material and must remain owner-only.

For the current login, `com.pi.remote-daemon.roll24` runs the new service on 4174. Its temporary job definition lives in ~/.config/pi-remote-daemon/roll24.plist, outside the LaunchAgents directory. The original `com.pi.remote-daemon` process continues serving its old in-memory sessions on 4173. The new server checks authentication and the old listening process before relaying prior session identifiers. New sessions run in the new process. Health reports each process’s own sessions. This transition is for the existing single-user configuration and rejects an identity allowlist. The normal server does not enable forwarding.

After the next normal logout and login, the original LaunchAgent reads the updated private configuration and serves 4174 directly. Do not bootstrap the temporary job again. In-flight work and interactive shells do not survive logout. A copied configuration or a raw session identifier cannot restore them. Verify the active service with `node scripts/probe.ts` inside pi-remote-daemon. To diagnose the transition, inspect the two launchd labels and loopback listeners separately.

### Build 25 and 26 rolling upgrade

Build 25 (never installed on a device; build 26 adds the unfolded side canvas and is the one deployed) makes Chat the ordinary Pi session on the read-only `knowledge` workspace, so the phone needs the daemon that carries the new Chat policy and block grammar. The same pattern as build 24 was repeated one step further: `com.pi.remote-daemon.roll25` (job definition in ~/.config/pi-remote-daemon/roll25.plist) serves 4175 and relays earlier session identifiers to the build 24 process on 4174, which still relays to the original on 4173. The private configuration now specifies 4175; its backup is config.before25.json and must remain owner-only. Only the upstream of the 8455 listener changed. After the next normal logout and login the original LaunchAgent serves 4175 directly; do not bootstrap either temporary job again.

Model web search in Chat is an owner opt-in: `chatWebSearch` in the private configuration is `off` (default), `local`, `exa` or `perplexity`. With the last two, the model's search terms leave the Mac. `perplexity` reads its key from 1Password Connect: `~/.config/pi-remote-daemon/web-search-key.json` (mode 0600) holds `connect`, `tokenFile`, `vault`, `item` and `field`, never the key. While Perplexity refuses, Exa is asked instead.

### Open Chat rolling upgrade (2026-12-17)

The daemon that carries the Chat folder setting (`/api/v1/control/chat`, open Chat) runs as `com.pi.remote-daemon.roll26` on 4176, with its job definition in ~/.config/pi-remote-daemon/roll26.plist. It relays earlier session identifiers to the roll25 process on 4175, which stays up with the two before it. The 8455 listener now points at 4176; no other Serve route changed. The configuration backup is ~/.config/pi-remote-daemon/config.before26.json and must remain owner-only. The Chat folder is `HomeAgentic/PiChat` under codeRoot, stored in pi-studio-chat.json in the agent directory.

### Open Chat reload and handoff upgrade (2026-12-17)

`com.pi.remote-daemon.roll27` on 4177 added Open Chat reload and forwarding for `sess_knowledge_` session IDs. `com.pi.remote-daemon.roll28` on 4178 adds structured OpenSpec handoffs. `com.pi.remote-daemon.roll29` on 4179 (2026-12-17, build 41) adds the A2UI chat surface policy and catalog and relays to 4178. The tailnet 8455 listener now targets 4179. Earlier processes remain available through the relay chain for existing sessions. Start a fresh Chat on the latest process for the new handoff flow. At the next normal login the permanent LaunchAgent reads port 4179 directly; do not bootstrap the temporary jobs again. Keep `config.before27.json`, `config.before28.json` and `config.before29.json` owner-only.

Before reverting the 8455 destination, verify the earlier listener's owner and that no new work relies on the current listener. Changing it back strands new sessions. Avoid a global Tailscale reset. Do not uninstall Pi Studio to undo an update. Uninstalling removes its Keystore pairing and local installations.

### Release 1d662324 rolling upgrade (2026-12-18)

`com.pi.remote-daemon.roll31` on 4181 runs the release `~/.local/share/pi-remote-daemon/releases/1d662324aef1` (continue handoffs, the packaged-Chat switch, sessions without `NODE_ENV`, terminals that start, and the pinned OpenSpec CLI). It relays earlier session identifiers to roll30 on 4180, which keeps the rest of the chain. The tailnet 8455 listener now targets 4181; no other Serve route changed. The private configuration specifies 4181; its backup is `config.before31.json` and must remain owner-only. `~/.local/share/pi-remote-daemon/current` points to this release, and `~/Library/LaunchAgents/com.pi.remote-daemon.plist` was reinstalled from `install-agent.sh` (its only script is `current/pi-remote-daemon/src/main.ts`; the earlier file is kept as `agent.before31.plist`). At the next normal login the LaunchAgent serves 4181 from the release; do not bootstrap the temporary jobs again. The original LaunchAgent process and roll24 to roll29 still run from `~/Code/pi-android` until that logout; do not move or switch that checkout before then.

### Roll out a daemon release (rollout.sh)

From 2026-12-18, use the rollout script instead of writing a `rollN.plist` by hand. Run it from `pi-remote-daemon` with Node 24:

```sh
PI_DAEMON_NODE=/Users/ryder/mcp-runtime/node-current/bin/node bash scripts/rollout.sh status
PI_DAEMON_NODE=/Users/ryder/mcp-runtime/node-current/bin/node bash scripts/rollout.sh deploy <commit-or-tag> [--older] [--dry-run]
PI_DAEMON_NODE=/Users/ryder/mcp-runtime/node-current/bin/node bash scripts/rollout.sh retire [--legacy] [--dry-run]
```

`status` lists every daemon job with its port, live sessions, attached connections and whether it supports handover (`*` marks the configured port).

`deploy` builds the release with `release.sh` (or reuses an existing one), writes the next `rollN.plist` linked to the running daemon, backs up `config.json` to `config.beforeN.json` and sets the next port, starts the job, checks it on loopback (health and the live-session listing), then points the tailnet listener 8455 and the `current` link at it. If the checks fail, it stops the new job and restores the config; the listener is untouched.

The commit has to be the latest `main`. To go back to an earlier release, add `--older`.

After a deploy, the new daemon moves each session off the earlier daemons when it is idle: no turn running, no terminal open, and no frames for 20 seconds. The move keeps the session ID and conversation file. The phone reconnects by itself (close code 4009) and shows the same conversation. A busy session moves after it finishes. `deploy` waits up to 90 seconds for this and then retires what is empty by itself; a daemon that still has a working chat goes with the next deploy.

`retire` stops old daemons from the old end of the chain once they hold nothing and nothing is connected, and moves their plists to `~/.config/pi-remote-daemon/retired/`. It never stops the configured daemon or the login agent's job. Daemons from before handover (`legacy` in `status`) cannot give their sessions up; `retire --legacy` stops them only when nothing is attached, ending their idle sessions. Those conversations stay on disk and reopen in a fresh process from the drawer.

Rollback: `tailscale serve --bg --https=8455 http://127.0.0.1:<previous port>`, restore `config.beforeN.json`, and `launchctl bootout gui/$UID/com.pi.remote-daemon.rollN`. Sessions already moved run on the newer daemon until it stops; their conversations are on disk.

From 2026-12-25, `deploy` starts the daemon through Studio Launcher (`~/Applications/Studio Launcher.app`, source in `~/Code/studio-launcher`), a signed app with Full Disk Access. macOS then attributes file access by the daemon and its chats to the launcher, so a new Node version or tool does not raise a privacy prompt. launchd shows the launcher's process ID; the daemon is its child, and `status` shows the daemon's. If the launcher is missing, the daemon starts directly and `deploy` says so. AppleScript that controls another app does not work in chats on these daemons.

### Release 502fe8a7 rollout (2026-12-18)

The first rollout with `rollout.sh`: `com.pi.remote-daemon.roll32` on 4182 runs `~/.local/share/pi-remote-daemon/releases/502fe8a75ab3` (live-session listing, open-on-file, handover, adoption). It relays to roll31 on 4181, which keeps the chain down to the login agent on 4173. The tailnet 8455 listener targets 4182 and `current` points at the release. roll24 to roll31 predate handover, so nothing moved automatically; they are listed by `rollout.sh status` as `legacy` and are retired only with the owner's approval (`retire --legacy`). Backup: `config.before32.json`.

### Release 6439491f rollout (2026-12-18)

`com.pi.remote-daemon.roll33` on 4183 runs `releases/6439491f0e3c`. It is the first rollout whose previous daemon (roll32) supports handover: an idle test session opened on roll32 moved to roll33 6 seconds after the deploy and kept its session ID through the tailnet. roll32 stays up because it relays to roll31 and the older chain. The tailnet 8455 listener targets 4183. Backup: `config.before33.json`.

With the owner's approval (2026-12-18), `rollout.sh retire --legacy` stopped roll24 (4174) and roll25 (4175), ending 1 and 4 idle sessions; their plists are in `~/.config/pi-remote-daemon/retired/`. roll26 (4176) has a client attached, which keeps it and every daemon above it that relays to it (roll27 to roll32). The login agent on 4173 stays until logout. Later the same day, at the owner's request, roll26 and then roll31 were stopped by hand (`launchctl bootout`, plists moved to `retired/`) although each had a client attached: the phone's background connections to old sessions (an Open Chat and an `enable-open-chat-resource-reload` session on roll26; two `pi-studio-extensions` and two `pi-android` sessions on roll31). The active conversation was on roll33 and unaffected. `retire --legacy` then stopped roll27 to roll30 and roll32. Remaining: the login agent on 4173, which ends at logout, and roll33 on 4183.

### Release ec6bfdd3 rollout: Idea mode and Scratch (2026-12-19)

`com.pi.remote-daemon.roll34` on 4184 runs `releases/ec6bfdd38de9` (`unify-chat-into-idea-mode`: every session loads `idea-extension.mjs`, Chat is Scratch, `POST /sessions/:id/move`). roll33 on 4183 hands its idle sessions over as usual; the tailnet 8455 listener targets 4184. Checked on loopback right after the deploy: a new Scratch session opens in `HomeAgentic/PiChat` on `google-ai-ultra/gemini-helium` at high thinking with Idea mode on. Build 53 on the phone keeps working against it (its Chat | Code switch still opens Scratch and projects); the bulb arrives with the next app build. Backup: `config.before34.json`.

### Modern release (target 36), build 52 (2026-12-19)

`PI_TARGET_SDK=36 bash tools/build-studio-release.sh` builds the same privately signed app with target SDK 36 (the default since 2026-12-25; CI no longer builds target 28). It installs over a target-28 build in place and keeps all data, since the key is the same. Installed on the Fold8 over build 50 (first-install time unchanged, back in its Mac session) after an in-place 51 → 52 upgrade on the Galaxy A35 test phone kept its Ubuntu runtime and session. Under target 36, built-in Termux is unavailable (W^X) and Ubuntu runs through tawcroot. Google Play Protect on Android 16 blocks target-28 installs that are not already present ("built for an older version of Android"); the target-36 build installs without it. The Fold8 only uses the Mac, so it had no on-phone runtime to carry over.

### Design boards: release 95f3534d and build 60 (2026-12-22)

`com.pi.remote-daemon.roll44` on 4193 runs `releases/95f3534da292`, whose Idea mode prompt sends UI design requests to design boards. Backup: `config.before44.json`. The `design_board` tool and `design-board` skill come from `~/Code/pi-studio-extensions/packages/pi-design-boards`, enabled in `~/.pi/agent/settings.json` (backup `settings.json.before-design-boards`). Sessions opened before that need a reload to get the tool. Build 60 (0.4.3-studio.38, target 36) adds the native board viewer and is installed on the Fold8 over build 59 with its data kept. To switch boards off, remove the package from the settings; boards already in projects stay as files.

### Archive on the Mac: release 198d0cd3 and build 62 (2026-12-22)

`com.pi.remote-daemon.roll46` on 4195 runs `releases/198d0cd35e17`. Backup: `config.before46.json`. It keeps archived chats and projects, pins and the auto-archive policy in `~/.pi/agent/studio-library.json` and serves them at `GET` and `POST /api/v1/library`; every session gets the `archive_chat` tool, which archives its own chat after the owner approves. A damaged file answers 503 and is never overwritten. Build 62 (0.4.3-studio.40, target 36) shows that record, copies the phone's old records to it once, and is installed on the Fold8 over build 61 with its data kept.

### Attachments and automatic Idea mode: release 027abc88 and build 61 (2026-12-22)

`com.pi.remote-daemon.roll45` on 4194 runs `releases/027abc887193`. Backup: `config.before45.json`. It adds `POST /api/v1/attachments`: files attached on the phone in a Mac session are stored in `~/.pi/attachments/<date>-<id>/`, at most 2 GB each (`maxAttachmentBytes`, `attachmentsRoot` in the daemon config), and are never cleaned up automatically because conversations refer to them. The same release turns on automatic Idea mode (`ideaClassifier`; set it to `off` to stop sending messages to the decision model). Build 61 (0.4.3-studio.39, target 36) uploads files and is installed on the Fold8 over build 60 with its data kept. A 5 MB upload through the tailnet address was compared byte for byte.

### New chat fixes: build 63 (2026-12-22)

Build 63 (0.4.3-studio.41, target 36) is installed on the Fold8 over build 62 with its data kept. App only; the daemon is unchanged. A late answer no longer reaches a chat the owner moved to, a new chat in Scratch asks for an empty session, unsaved Mac chats are listed under their project, and closing a connection with one request waiting no longer crashes the app. `FreshChatLiveTest` covers these against `idea-lab.ts`, whose sessions take six seconds to give way after a message containing "slow".

### Returning to a working session, and faster switching: build 64 (2026-12-22)

Build 64 (0.4.3-studio.42, target 36) is installed on the Fold8 over build 63 with its data kept. Coming back to a session whose turn is running shows the open step as running and offers stop. A tapped conversation shows at once and loads its newest messages first. The phone attaches with `GET /api/v1/sessions/:id/history?messages=0`, which leaves the messages out.

`com.pi.remote-daemon.roll47` on 4196 runs `releases/e5ebaddfebf3` (tag `studio-64`). Backup: `config.before47.json`. All eight sessions were idle and moved over; the largest attach reply fell from 19 MB to 5 KB. The twelve older daemons (roll33 to roll46) held no sessions and were retired the same day.

### Progress report card: release e0cf6ab9 (2026-12-23)

`com.pi.remote-daemon.roll48` on 4197 runs `releases/e0cf6ab9d2a6`. Backup: `config.before48.json`. Both Idea mode prompts teach the progress report card (openspec `progress-report-card`). Prompt only: no app update for Mac sessions; on-device sessions get it with the next app build.

### Archive offer when all is done: release 0a3ccaa3 (2026-12-23)

`com.pi.remote-daemon.roll49` on 4198 runs `releases/0a3ccaa3535d`. Backup: `config.before49.json`. A finished progress report ends with Archive chat (openspec `offer-archive-when-done`). Prompt only; no app update.

### Deploy the daemon from a release

The daemon reads files from its own tree every time it starts a Pi session: `app/src/main/assets/guest/sdk-host/host.bundle.mjs`, `pi-remote-daemon/src/idea-extension.mjs` (with `app/src/main/assets/pi-extensions/pi-android-bridge/idea.ts`), `docs/design/genui-library/catalog.json` and `pi-remote-daemon/scripts/fastmail-connect.py`. A daemon that runs from a working checkout therefore changes behaviour when someone switches branch or pulls, and every process in the relay chain picks up the same new files. Run launchd jobs from a release instead.

```sh
cd pi-remote-daemon
PI_DAEMON_NODE=/Users/ryder/mcp-runtime/node-current/bin/node bash scripts/release.sh <commit-or-tag>
```

`release.sh` copies those runtime files from the commit with `git archive` (never from the working tree), keeps the repository layout so the relative paths resolve, runs `npm ci --omit=dev` with Node 24, checks that the server, the native PTY module and the A2UI catalog load, writes `RELEASE.json` (commit, ref, Node path and version) and makes the copy read-only. It prints the release directory, `~/.local/share/pi-remote-daemon/releases/<12-character commit>`, and refuses to overwrite an existing one. Set `PI_DAEMON_RELEASES` or pass a second argument to build elsewhere.

For a rolling upgrade, point the new `rollN.plist` at the release: `ProgramArguments` are the Node binary, `<release>/pi-remote-daemon/scripts/rolling.ts`, the previous process id and the previous port; `WorkingDirectory` is `<release>/pi-remote-daemon`. Everything else follows the rolling pattern above. To make the next login use the release, edit `ProgramArguments` (`<release>/pi-remote-daemon/src/main.ts`) and `WorkingDirectory` in `~/Library/LaunchAgents/com.pi.remote-daemon.plist`; editing the file does not affect the running job, so do not boot it out. Keep a release until no process runs from it (`lsof -nP -iTCP -sTCP:LISTEN` and `launchctl print` show each job's path), then remove it with `chmod -R u+w <release> && rm -rf <release>`.

Point the stable link `~/.local/share/pi-remote-daemon/current` at the release the LaunchAgent should start at login:

```sh
bash scripts/activate.sh ~/.local/share/pi-remote-daemon/releases/<12-character commit>
```

`activate.sh` accepts only a release built by `release.sh` (it has `RELEASE.json`) and refuses a checkout. It replaces the link atomically. Node resolves the link to the real release path when a process starts, so re-pointing it never changes a daemon or relay that is already running. `scripts/install-agent.sh` writes a LaunchAgent whose only script is `current/pi-remote-daemon/src/main.ts`, with `current/pi-remote-daemon` as its working directory; `--print-plist` shows the plist without installing it. Rolling jobs keep naming their own release directory.

Processes started before releases existed (the original LaunchAgent and roll24 to roll29, all on 2026-12-17) run from `~/Code/pi-android`. Until they end at the next normal logout, keep that checkout's files as they are, and do not move the checkout. As of 2026-12-18 the installed `com.pi.remote-daemon.plist` lists two `main.ts` paths; `main.ts` ignores the second. Reinstall it from `current` at the next redeploy.

## Studio launcher

The source is `brand/pi-launcher-preview.svg`. Run `python3 tools/studio-launcher.py` to regenerate the Android layers and use `--check` to detect stale resources. The central 72 units of the 108-unit canvas are visible at rest. Android supplies the launcher mask and can tint the monochrome silhouette. The regular launcher uses the original glaze, shadows and cobalt speckle paths. The π outline comes from Adobe Source Serif 4 Semibold Italic (SIL OFL 1.1).

With ANDROID_HOME set, run `python3 tools/check-studio-launcher.py app/build/outputs/apk/release/app-release.apk` to verify the manifest and compiled layer references after resource shrinking.

## Scratch, projects and Idea mode

Every Mac session is the same kind of Pi session with its normal tools, terminal and files (openspec `unify-chat-into-idea-mode`). Sessions run in a project folder (`repo:<name>` or `worktree:<repo>:<name>`) or in **Scratch**, the folder for conversations that belong to no project. Scratch is the daemon's `knowledge` workspace: the folder set under Settings, Target, "Scratch folder" (relative to `codeRoot`, stored in `pi-studio-chat.json`), or `knowledgeRoot` when none is set. Its conversations are stored like any project's (see [Where chats are stored](#where-chats-are-stored)). The empty chat shows the folder this session runs in; tapping it opens the folder picker with Scratch first. The header subtitle reads `Scratch · Computer` or `<folder> · Computer`.

### Where chats are stored

Mac chats are in Pi's own folders, `~/.pi/agent/sessions/--<project path>--/`, so `pi -r` in a project folder lists the chats started on the phone and the phone lists the ones started in desktop Pi (openspec `standard-session-storage`). Worktree chats are under the worktree's own path. Scratch chats are under the Scratch folder; desktop Pi may ask to trust that folder the first time. Chats from folders that are not Studio workspaces show as unavailable on the phone. Chats run by the phone's own engine stay on the phone in its flat `sessions` folder.

Use a chat in one place at a time. Pi does not lock chat files, so continuing one in desktop Pi while it is open on the phone can split its history.

Before this change project chats lay directly in `sessions/` and Scratch chats in `knowledge-sessions/`. Both are still read. To move them, with the current daemon running:

```sh
node pi-remote-daemon/scripts/session-storage.ts          # what would move
node pi-remote-daemon/scripts/session-storage.ts apply
node pi-remote-daemon/scripts/session-storage.ts undo
```

The daemon skips chats that are open or were written to in the last 10 minutes; run `apply` again later for those. Close any desktop Pi started with `--session-dir` first, because the daemon cannot see it. Each run keeps copies in `~/.pi/agent/session-storage-backup/<time>/`; delete them once you no longer need `undo`. They also hold chats you delete later.

**Before going back to a release without this change, run `undo`.** Older releases list only the flat folders. Chats created since the change stay in the standard folders and are visible to desktop Pi.

**Idea mode** is the light bulb after the model capsule in the composer. On, the model gets the full guidance: `pi-ui` blocks, every `a2ui` surface, Mermaid and maths (about 5k tokens). Off, it gets the coding set (about 700 tokens): the core blocks plus the `PlanReview` and `Confirm` surfaces, drawn only at the end of a run or when Pi is blocked on the owner. It never changes the tools. The state belongs to the conversation (an `idea.mode` session entry) and is published as the extension status `idea`; the app sends `/idea on|off` through the prompt path, which works mid-turn and adds no message. Long-press the bulb for what it does. New Scratch sessions start with it on and new project sessions with it off. On-device sessions have the same bulb (`pi-android-bridge`), without research or agent functions.

**Automatic Idea mode** (openspec `auto-idea-mode`, Mac sessions only). Before each run the host chooses the guidance, so the bulb can change by itself:

- While a `pi-goal-loop` goal is active: off. No model is asked.
- For a message the owner sends: a decision model labels it. Thinking, choosing or designing turns it on; carrying out work turns it off; a quick question keeps it. An error, an unsure answer or more than 0.8 s also keeps it.
- Tapping the bulb pins the mode for that conversation. `/idea auto` hands it back.

`ideaClassifier` in the private configuration names the decision model as `provider/model` (default `openrouter/~typesafe/jev-latest`), or `off` to keep only the goal rule. **Privacy:** for each unpinned message, up to 4,000 characters of it and the last 800 of the previous reply (cards and code removed) go to that provider. Tool output, files and images do not. To compare models, run `node pi-remote-daemon/scripts/idea-classifier-eval.ts [provider/model ...]`.

**Personas.** A folder's own `.pi/settings.json` (`defaultProvider`, `defaultModel`, `defaultThinkingLevel`) sets the model a new session there starts with. The daemon trusts the Scratch folder, so its file applies without a trust prompt: on this Mac `HomeAgentic/PiChat/.pi/settings.json` pins `google-ai-ultra` / `gemini-helium` / `high`. Picking another model in a session does not change the file (Pi writes model changes to the global settings). When the folder's model is unavailable, the session starts on a model Pi can use and shows a notice naming both.

**Move to project.** In Scratch, Pi may offer a move block ("Continue in reader") when the conversation is clearly about one of the Mac's projects, and the ⋯ sheet has **Move to project**. `POST /api/v1/sessions/:id/move` with `{"workspaceId":"repo:<name>"}` copies an idle Scratch conversation into the project's sessions (with its Idea mode), leaves a "Continued in <project>" note in the original, and answers `{"workspaceId","sessionFile"}`; the app then opens the copy there. 403 for a destination that is not a project or a source outside Scratch, 409 while a turn runs, 422 when nothing is saved yet.

**Research and safety.** `knowledge_search` (notes, mail, calendar, and web when `chatWebSearch` allows) and the A2UI agent functions are available in every Mac session. The read-only Chat policy is gone: retrieved mail, web and note text can reach a session that also has a shell. Treat it as untrusted material; the tool and the prompt say so, but nothing enforces it. The confirm gate (`chatConfirmTools`) still asks before send, schedule, spend and delete tools in Scratch, and does not run in project sessions. The full Studio credential is privileged either way.

- Obsidian search uses the verified local stdio server from ~/.config/obsidian-tailnet/discovery.json. The search action requests five results. Adding a source puts it into a draft for review.
- Fastmail and Calendar use the Mac’s configured provider. See [Verify Fastmail on the Mac](#verify-fastmail-on-the-mac). The Android app never needs a mail password.
- **Web · Exa** submits the typed search terms to [Exa MCP](https://exa.ai/docs/get-started/exa-mcp) only when you choose Search with Exa. It returns up to five cited results. Exa is unavailable to the model and the scheduled watcher. Changing sources clears the search field. **Local search** requires a trusted local MCP server with a web_search tool accepting query and limit. The optional owner-only ~/.config/pi-remote-daemon/web-search.json holds an absolute command and args array. Do not put tokens in args.
- The watchedProjects setting is an array of folder names directly under codeRoot. It defaults to pi-android. A startup scan and subsequent 15-minute scans publish changed OpenSpec proposals to heartbeat.jsonl with a separate source file in knowledgeRoot. Unread state persists. Briefings appear as **For you** in Sessions while paired. Opening one switches to Scratch, starts a new session there and puts its seed in the composer. Nothing is submitted until Send.
- Project status reads OpenSpec proposals and uses the local Beads board if available. Otherwise projectEpics maps a folder to its epic on the personal board. A project prepared earlier on the personal board keeps being read there after its repository gets its own board.

### Chats that need attention

The daemon notes for each chat whether it asked something, failed, or has an unread reply. `GET /api/v1/attention` returns the list, `/ws/v1/attention` sends it after every change, and `POST /api/v1/attention/seen` clears a chat up to a time. Unread results are kept in `studio-attention.json` in the agent directory; deleting the file only forgets them. Open questions live in the session process. The app shows the list on top of the Sessions drawer and raises Android notifications from its own connection, without a push service, so nothing arrives while the app is not running. Under **Settings → Chat & Messages → Notifications**, "Deliver on time" exempts the app from battery optimization.

Released 2026-12-23: `com.pi.remote-daemon.roll53` on 4203 runs `releases/19a5c5effe2c` (backup `config.before53.json`), and build 68 (0.4.3-studio.46, target 36) is on the Fold8 over build 67 with its data kept. The build also contains openspec `chat-gestures-and-pin`. A chat still held by roll52 is tracked once it has moved.

Build 69 (0.4.3-studio.47, target 36) went on the Fold8 over build 68 on 2026-12-23 with its data kept. It adds openspec `shared-notice-surface`; the daemon is unchanged.

### Scheduled briefings

All external watchers start disabled. The optional `briefings` object in the private daemon config can enable specific sources. Use repository names in owner/repository format. GitHub reads through the Mac's authenticated gh CLI. Choose notes for a local vault query. The web source uses only the owner-configured local MCP. Calendar and mail use the same provider as manual search. Queries and results may be private. Keep the config, feed, and source files owner-only.

```json
{
  "briefings": {
    "pullRequests": ["heikeyangle-code/pi-android"],
    "research": [{"source": "notes", "query": "Pi Studio"}],
    "calendar": false,
    "mailQueries": []
  }
}
```

The daemon polls every 15 minutes. Repeated PR updates with the same timestamp and identical research results do not create duplicate cards. Provider errors appear separately from an empty feed. The scheduled monitor never sends a prompt or creates a task.

### Set up a change from a brief

The change is made from the brief you tapped, whatever was said after it (openspec `fix-openspec-brief-handoff`).

1. Finish the current turn. On a brief, choose **Set up change**. The repository is preselected when the brief names one of the Mac's projects, by folder name or by its current or former path; a path that is not a project is never used. Change names follow OpenSpec: 2 to 48 characters, lowercase letters, numbers and single dashes. A longer name is shortened at a word, and the original stays on screen.
2. Choose **Preview**. It creates nothing and ends in one of two ways:
   - **Complete.** You see what differs from the brief, every file exactly as it will be written, the board, the starting commit and the destination. If the change name or the repository is not the brief's own, turn on **Use these names** first; the Mac refuses the setup without it. A path that only spelled the same repository differently is shown and needs no agreement. The preview expires after ten minutes and works once. A changed conversation, base commit or board requires another.
   - **Not complete.** Every missing or invalid field is listed and there is nothing to confirm. **Ask Pi to complete it** puts a message naming those fields in the composer; you send it. If a later reply holds a newer version of the same plan (same change name or title), start from that card.
3. **Create and open** creates `feat/add-search` in `<repository>/.worktrees/add-search` from the reviewed commit. Local edits stay in the original checkout. A new repository gets a main branch and an empty initial commit. The daemon writes the proposal, design, one spec per capability, and unchecked tasks under `openspec/changes/add-search`, plus `handoff.json` with the base, branch and Beads command (`bd`). The epic and its two tasks go on the repository’s own Beads board. A repository without one gets a new board, and the preview says so: the board is built apart and moved in as `.beads/`, untracked, with no commit and no remote, so commit it and add a remote yourself if you want it synced. The personal board is no longer used for new changes. It commits nothing. **Keep going until it’s done** in the preview writes the first message as a `/goal`; it is off by default and the message still waits for you to send it.
4. The daemon then runs `openspec validate --strict` and reads the apply state from its bundled OpenSpec. When both pass, the session switches to the new worktree with an editable starter in the composer. Otherwise the sheet says **Created, but not ready** and lists what OpenSpec reported; the files are kept, and **Open to correct it** drafts a message about fixing the plan only. OpenSpec giving no usable answer counts as not ready.

Setting up a change is not permission to implement it. Nothing is sent or started, and the review task blocks the implementation task in both cases. The switch closes terminals on the previous project, so finish any active work first. You can reopen a prepared project from **Choose a folder**.

For clients: the preview request carries `briefFingerprint`, the SHA-256 of the card's text with each line trimmed and empty lines dropped. The answer has `planning` (`complete` or `blocked`), `diagnostics`, `corrections`, `artifacts` and a `nonce`, which is null when blocked. The confirmation repeats accepted corrections as `accepted: {"change": "…", "repo": "…"}` and gets 428 without them. The result carries `readiness`. `GET /api/v1/health` advertises this as `capabilities.brief: 1`; the app asks for a Mac update when it is missing. A request without a fingerprint, from an app before this change, is served only when the newest reply holds exactly one complete brief with that change name and repository, and is refused with 400 otherwise. The rules both sides share are in `pi-remote-daemon/test/fixtures/handoff-contract.json`.

Released 2026-12-23: `com.pi.remote-daemon.roll51` on 4201 runs `releases/15600454c7a1` (backup `config.before51.json`), and build 66 (0.4.3-studio.44, target 36, tag `studio-66`) is on the Fold8 over build 65 with its data kept. Neither contains the bench work that reached `main` just after (openspec `bench-jump-and-gutter`).

Released later the same day: `com.pi.remote-daemon.roll52` on 4202 runs `releases/e6d29a3de53e` (backup `config.before52.json`), and build 67 (0.4.3-studio.45, target 36) is on the Fold8 over build 66 with its data kept. Both contain the handoff work of build 66 and `bench-jump-and-gutter`.

If preparation fails, the daemon attempts to close only the issues it just created, remove unchanged generated files and remove its own clean worktree. Changed or partially created checkouts and a newly initialized repository may remain for inspection. Check the destination and board before retrying after a connection loss.

Run `npm run check` and `npm test` in pi-remote-daemon with Node 24, Git, bd and openspec available. Use `STUDIO_LIVE_GITHUB=1 STUDIO_LIVE_EXA=1 npm test` to opt into read-only public provider checks. Integration tests use temporary repositories and embedded boards.

### Continue an existing change

The same control API can continue a change that already exists, in a fresh session, without creating anything. It is a separate intent: a request is either a new-change request (the fields above, no `intent`) or a continue request with `"intent":"continue_change"`. Both shapes are strict, so neither can be mistaken for the other, and an older daemon answers a continue request with 400 and creates nothing.

1. `POST /api/v1/control/changes` with `{"workspaceId":"repo:<name>"}` (or `worktree:<repo>:<name>`) lists the workspace's OpenSpec changes with task counts.
2. `POST /api/v1/control/handoff/preview` with `{"intent":"continue_change","sourceSessionId":"sess_…","targetWorkspace":"repo:<name>","change":"<name>"}`. The source is any idle session this daemon owns, in Scratch or a project. The answer shows the project path, branch, revision, upstream and ahead/behind counts, task progress, open tasks, the change's files, warnings (local-only, behind, diverged, detached, no upstream, untracked or edited change files, other edits), `"creates":[]` and a nonce. It contains no conversation text and changes nothing.
3. `POST /api/v1/control/handoff` with `{"intent":"continue_change","nonce":"…","approveOpen":true}` re-checks the source and the change (documents, revision, branch), then reserves one session ID for the destination and answers `{"prepared":true,"started":false,"sessionId":…}`. Repeating the same nonce, for example after a lost response or a double tap, returns the same session; nothing is provisioned twice. The client opens it with `POST /api/v1/sessions` and `{"workspaceId":…,"sessionId":<reserved id>}`, so two handoffs into one workspace never swap sessions.

Status codes: 400 invalid request; 403 a destination outside the code root, a hidden name or a linked change; 404 unknown source session; 409 the preview is stale (the change, revision or branch moved) or expired (ten minutes); 410 the source is held by an earlier daemon in the relay chain (reopen it first); 422 no such change in the destination; 423 the source is busy or not open; 503 OpenSpec gave no usable answer. A new-change request whose change, branch or worktree already exists now answers 412, so the app can offer to continue it instead. `GET /api/v1/health` lists `capabilities.handoff`: `["new_change","continue_change"]`; a daemon without that field supports new changes only.

The daemon runs OpenSpec from its own pinned dependency (`@fission-ai/openspec`), so releases never depend on `PATH`. Set `openspecCli` in the daemon config to use another copy.

### Verify Fastmail on the Mac

Pi pairing and Fastmail sign-in are independent. A Studio token only authenticates the phone to the Mac. Never enter a mail or CalDAV password in Pi Studio. The daemon calls Fastmail MCP for a draft-excluding mail search and a seven-day calendar view. Results contain individual source IDs. Calendar server URLs and recipient and attendee lists are omitted.

On this Mac the daemon uses the hosted Fastmail MCP at `https://api.fastmail.com/mcp`. The owner-only file `~/.config/pi-remote-daemon/fastmail-connect.json` contains only `{"provider":"fastmail-mcp"}` and must have mode 0600. The adapter runs the HomeAgentic onepassword-mcp virtual environment and the op-connect-items helper. It selects the unique **Fastmail MCP** item through 1Password Connect, checks the endpoint, and reads the concealed credential through a private pipe for each request. The host makes only the read requests `search_email` and `search_events`. Do not put a credential in that file, in Android, or on the command line.

Without that file, Studio retains the original listener at `http://127.0.0.1:8091/mcp`, which needs a working JMAP account and CalDAV configuration. A failure with the hosted provider selected does not forward the request to another service. The existing shared proxy configuration is unchanged.

From `pi-remote-daemon`, run `STUDIO_REQUIRE_FASTMAIL=1 node --test test/fastmail.test.ts` to require both services. This performs a synthetic search and checks the calendar response. It does not send mail or modify the calendar. Diagnostics show only fixed status codes. A working account with no matches can return an empty list.

- `mail_auth` means the Mac's mail sign-in failed. Check the existing Fastmail MCP account configuration.
- `calendar_setup` means Fastmail MCP has no CalDAV configuration.
- `calendar_auth` means the configured CalDAV sign-in failed.
- `unavailable` covers connectivity and unreadable provider responses.

For a diagnostic run that also accepts safely reported provider failures, use `STUDIO_CHECK_FASTMAIL=1 npm test`. Only the strict check above establishes live access.

### The owner's Rakazo agent

One agent from a Rakazo server on the same Mac can stand in a pill at the bottom of Sessions, as one ongoing chat with its own screen (openspec `add-agent-chat`). The daemon signs in to Rakazo and relays; the phone never receives the session. Without the setup below, or with an older daemon, Sessions looks as before.

**Set up**, on the Mac, from the running release or a checkout:

```bash
cd pi-remote-daemon
node scripts/agent-setup.ts                  # API address, web address, email, password (not shown), agent
node scripts/agent-setup.ts --artwork DIR    # optional: the character
node scripts/agent-setup.ts --remove         # forget the agent and its session
```

The API address must be `http://127.0.0.1:<port>`; the web address is the one opened in a browser, and Rakazo must accept it as its own. The running daemon notices the files within a few seconds. They are owner-only and lie beside the daemon configuration: `agent.json` (addresses and agent), `agent-session.json` (the session; the password is not kept), `agent-state.json` (stopped runs and the last failure seen) and `agent-artwork/`.

**Artwork** is private and never part of the app or this repository. `DIR` holds a PNG or WebP spritesheet and `artwork.json`: `{"sheet":"name.png","cell":{"width":192,"height":208},"poses":{"idle":{"frames":[[column,row,milliseconds]],"loop":true,"still":0}}}`. The poses are `idle` (required), `greet`, `work`, `ask`, `done` and `sad`; a missing one shows `idle`. `still` is the frame shown while Android's animations are off. One artwork pixel is drawn on one screen pixel. Without artwork there is a neutral icon.

Released 2026-12-24: `com.pi.remote-daemon.roll56` on 4206 runs `releases/03fbce5fdb22` (backup `config.before56.json`), with the artwork installed. Build 72 (0.4.3-studio.50, target 36) is on the Fold8 over build 71 with its data kept; it also contains the app half of `follow-moved-session-events` (`pia-1bk`), whose daemon half is in roll57. The A35 run is open (`pia-9co.3`).

Build 73 (0.4.3-studio.51, target 36) is on the Fold8 over build 72 with its data kept (2026-12-24): the agent's composer is made of the main composer's parts, multi-line text has even space around it in the whole app (openspec `share-composer-parts`), and the activity card change `pia-80x`. The daemon part of `share-composer-parts`, which sends the agent's own notes about a step, waits for the next rollout; until then no steps are shown.

Build 75 (0.4.3-studio.53, target 36) is on the Fold8 over build 74 with its data kept (2026-12-24): the agent stands on the dock at the bottom of Sessions, Pinned is one foldable card and a pinned chat is listed once (openspec `agent-in-sessions-dock`, `sessions-drawer-pinned-card`). It also contains the app half of `agent-everyday-cards` (`pia-gvp`), whose daemon half is not released yet.

A release built in a fresh worktree needs the files git ignores under `app/src/main/assets` and `app/src/main/jniLibs` copied from the main checkout first. `build-studio-release.sh` notices only some of them when they are missing, so compare the APK's `assets/` and `lib/` with the previous build.

**Clear chat** on his page deletes the conversation in Rakazo for good, after asking (openspec `clear-agent-chat`). It stops a running answer. His notes, files, instructions and routines stay. It helps when he repeats an old answer that is no longer true. The row needs a daemon that reports `canClear`.

**His screen** (openspec `agent-live-view`). "His computer" on his page, and "Open his screen" when he asks for help, show his live screen in the app. Watching is view-only on Rakazo's side. "Take control" holds a lease of 90 seconds that the app renews, for up to ten minutes after the owner leaves the app; closing the screen gives it back and answers nothing. "I'm done" and "Skip" answer his request. The phone gets no Rakazo session, only an address with an encrypted pass for one screen, at most an hour old. It must reach Rakazo's web address itself. The page comes from his computer and is not trusted: its WebView has no cookies, storage or files, and may load only from the pass's own address. What is typed into his browser can be read by programs on his computer.

While he uses his browser or desktop, the same screen streams in small in a slim row above the message box, which unfolds (openspec `live-view-in-chat`). The daemon names the run that drives (`driving`): while it works, while something waits for the owner, and for three minutes after his last use of the screen. The row neither wakes his computer nor keeps it awake.

`AgentScreenTest#theRealScreen` tries the real thing on a test phone: run a daemon on a spare loopback port with a copy of the agent files whose `webUrl` is Rakazo's loopback web address, reverse both ports with adb, and pass `-e liveScreen http://127.0.0.1:PORT -e liveToken TOKEN`. Stop that daemon and delete the copy afterwards: it holds the session.

**Limits.** One agent. Tested with Rakazo 0.41.0; any other release is named as untested on his page, because the daemon uses the connection of Rakazo's own apps, which is not a public API. All of it is in `src/rakazo.ts`. An approval offers yes and no to the action shown, and for an ordinary tool or a web page also Rakazo's "Always allow" (openspec `always-allow-ordinary-tools`). Payments never have it: `standing()` in `src/rakazo.ts` knows only the labels of harmless answers and hides tools whose name says that they pay. A connected app's tool that pays under a neutral name is not recognised. Rules are removed in Rakazo under Settings, Approvals. Passwords, codes, forms and files are left to Rakazo. No voice and no attachments. Alerts need the app running in the background, and battery saving can delay them. The hours he may interrupt are read from a sentence about proactive messages "between HH:MM and HH:MM" in his instructions; nothing enforces them.

**When something is wrong**

- *Sign in again on the Mac*: Rakazo rejected the session, which lasts seven days and is extended by use. Run `agent-setup.ts` again; Enter keeps the addresses. The daemon does not retry by itself.
- *Can't reach Rakazo*: start Rakazo. The daemon reconnects and missed messages arrive once, in order.
- *Can't reach the Mac*: messages written meanwhile stay on the phone and are sent once when it is back.
- *Untested version*: run the contract suite against that release before trusting it, then add its revision and build to `TESTED` in `src/rakazo.ts`.

**His model.** (openspec `agent-mail-and-model`) Rakazo has one model per agent and reads it when a run starts. For a message with `model` the daemon stores the choice in `agent-model-once.json`, sets the model, sends, and clears it when that run has ended, also after a restart. `POST /api/v1/agent/model {model|null}` sets it until it is taken back. `~/.config/pi-remote-daemon/agent-models.json` (mode 0600) lists what the picker offers, such as `["anthropic/claude-opus-5-6"]`; without it each account connected in Rakazo offers its own model. There is no picker when the account's main model is not Rakazo's local one. To take the model back by hand, clear it in his settings in Rakazo.

**Contract suite.** `DOCKER_CONTEXT=<a Docker that does not run your own Rakazo> npm run contract` starts a disposable Rakazo (`contract/rakazo.compose.yml`, scripted replies, no keys), runs the daemon against it and removes it. `RAKAZO_CONTRACT_TAG=vX.Y.Z RAKAZO_CONTRACT_VERSION=<expected name>` checks another release. It refuses the Colima profile `rakazo`.

**On a test phone.** `LAB_AGENT=1 node scripts/idea-lab.ts 4299` adds a made-up agent to the throwaway lab, with a control port on 4300 (`curl localhost:4300/greet`; words in `scripts/agent-lab.ts`) and `LAB_AGENT_ARTWORK=DIR` for a character. `adb reverse` both ports, pair through `StudioPairingTest`, then run `AgentLiveTest` with `-e agentLab yes`. `-e tour <prefix>` captures every screen of the board.

### Review the interface

There is no mode switch: the empty chat shows the session's folder, and the composer's bulb is Idea mode. The server icon in Settings opens the target picker. There is no separate client: `StudioRoot` shows `PiRoot`, and the Studio pieces live in `app/src/main/kotlin/app/pi/studio`. Keep the SDK, authentication and provider responses out of the UI layer. Use PiTheme, PiType, PiSpacing and existing components for new surfaces.

For visual review compare the same conversation at both display widths, with Idea mode on and off (the unfolded canvas pane opens only with it on). Check light and dark themes, high-priority filtering, the folded project sheet and the handoff review before any write. Keep original source content available for inspection. Never capture live mail, calendar results or credentials in a review gallery.

### Live bench

On a screen at least 640 dp wide, the chat shares the width with live cards when there is something worth showing: the active OpenSpec change with its Beads issues, the running command, changed files, pages read, and Pi's open or live surfaces. **Collapse** turns them into one bar above the composer. On a narrow screen they are summed up as pills in the status strip below the composer, which open the cards in a sheet. In the What's next list, a button on each change jumps to the last unarchived chat that worked on it (`GET /api/v1/workspaces/:id/spec-chats`), or starts a new chat with a draft. The rules are in `app.pi.studio.bench.LiveBench`. Spec and issue progress comes from `GET /api/v1/workspaces/:id/plan`, which only reads (`openspec list`, `tasks.md`, `bd --readonly`).

Live test counts need `pi-remote-daemon/scripts/pi-live-tests.init.gradle` in `~/.gradle/init.d/`. It does nothing unless `PI_LIVE_TESTS` is set, which only Studio sessions do. Delete the file to turn the counts off.

Released 2026-12-23: `com.pi.remote-daemon.roll50` on 4200 runs `releases/4331cef8ae42` (backup `config.before50.json`), the init script is installed on the Mac, and build 65 (0.4.3-studio.43, target 36) is on the Fold8 over build 64 with its data kept. Port 4199 belongs to `idea-lab.ts`, so `rollout.sh` skips it and any other port in use.

`com.pi.remote-daemon.roll54` on 4204 runs `releases/24fea4c9da14` (2026-12-23). Backup: `config.before54.json`. New Mac chats go to Pi's standard folders and both layouts are listed (openspec `standard-session-storage`). No app update.

Released 2026-12-24: build 73 (0.4.3-studio.51, target 36) is on the Fold8 over build 72 with its data kept, built from `92c8a241` on `feat/build-73`. The activity card says Working before and between tools (openspec `working-in-activity-card`). It does not contain `share-composer-parts` (`pia-0ge`), which reached `main` just before. App only.

Released 2026-12-24: `com.pi.remote-daemon.roll57` on 4207 runs `releases/38ccf0f39301` (backup `config.before57.json`), with build 72 already on the Fold8. A phone keeps receiving a chat's events after the chat moves to a new daemon, and a stream position counted in another host process gets a resync (openspec `follow-moved-session-events`). Apps before build 72 go silent after a move until they are restarted, so install the app before the next rollout.

Released 2026-12-24: `com.pi.remote-daemon.roll55` on 4205 runs `releases/93f15fae37f0` (backup `config.before55.json`), and build 71 (0.4.3-studio.49, target 36) is installed on the Fold8 over build 70 with its data kept. A chat an extension reloads, such as with `/sync` from `pi-turn-lock`, is redrawn, and a message an extension refuses is not shown as sent (openspec `redraw-reloaded-chat`). `ReloadedChatLiveTest` checks this against `idea-lab.ts` with `pi-turn-lock` in the lab's `agent/extensions`, a debug build paired as for `StudioMoveTest` (`-e reloadLab yes`), and `tools/reload-lab.sh <lab root>` running on the Mac.

In `idea-lab.ts`, a `reader` session answers "bench", "next", "share" and "stay" with work that fills the bench. Any session answers "brief" with a plan whose identifiers need correcting and "partial" with one that has gaps; `StudioHandoffLiveTest` sets them up with real taps (`-e ideaLab yes`, a fresh lab per run). `LAB_OPENSPEC=<script>` replaces the OpenSpec command to see a rejected change (`-e openspec blocked`).

The assistant packages of `pi-studio-extensions` (`pi-spaces`, `pi-outbox`, `pi-routines`) have native cards: `Space`, `HandOver` and `Watching` (openspec `draw-assistant-packages`). They read and change their data with `a2ui.call`, without a model turn. To check them, run the lab below with `LAB_PACKAGES=<pi-studio-extensions>/packages` and then `AssistantPackagesLiveTest` with `-e assistantLab yes`; it opens Messages and the calendar and sends nothing. `PackageCardsLiveTest` needs no lab.

To check Idea mode and moves on the test phone without the Mac's accounts, run `node pi-remote-daemon/scripts/idea-lab.ts 4199` (a throwaway daemon with a scripted model, a Scratch persona and `reader` and `pi-android` projects), `adb reverse tcp:4199 tcp:4199`, pair a debug build with `http://127.0.0.1:4199` and the printed token through `StudioPairingTest`, and run `StudioMoveTest` with `-e ideaLab yes`.

Asking where the work stands ("update?", "where are we?") gets a progress report card, with the bulb on or off: the steps, one suggested next step and Proceed, which sends `progress.proceed` with that step (openspec `progress-report-card`). When all is done, the card ends with Archive chat instead, which calls `archive_chat` (openspec `offer-archive-when-done`; Mac sessions only). `ProgressReportLiveTest` taps it against the same lab daemon; `idea-trigger-eval.ts --bucket progress` measures how reliably models draw it.

The retired `chatImplementation` and `chatPackagePath` settings are still accepted and ignored; the daemon logs a warning when they are set.

`com.pi.remote-daemon.roll58` on 4208 runs `releases/e095d34c8a17`, which sends the agent's own step notes instead of tool names. Backup: `config.before58.json`.

The linked agent is always taught to answer with cards: the daemon keeps one marked section at the end of his instructions in Rakazo (`src/agent-cards.ts`, openspec `agent-rich-replies`). Raise `CARDS_VERSION` whenever its text changes. To take it out for good, deploy a daemon without it first and then delete the section in Rakazo; otherwise it is added again.

`com.pi.remote-daemon.roll59` on 4209 runs `releases/e3bca507ce85` with the cards for the linked agent. Backups: `config.before59.json`, and his earlier instructions in `~/.config/pi-remote-daemon/agent-instructions.before-cards.md`. Build 74 (0.4.3-studio.52, target 36) draws and answers them and is installed on the Fold8 over build 73 with its data kept.

`com.pi.remote-daemon.roll60` on 4210 runs `releases/bf085257d0da`, which teaches the linked agent the everyday cards (openspec `agent-everyday-cards`, `CARDS_VERSION` 2). Backups: `config.before60.json`, and his earlier instructions in `~/.config/pi-remote-daemon/agent-instructions.before-cards-v2.md`. Build 75 (0.4.3-studio.53, target 36) draws them and is installed on the Fold8 with its data kept. Maps come from OpenFreeMap through MapLibre; the address is only in `ui/map/PiMapStyle.kt`.

`com.pi.remote-daemon.roll61` on 4211 runs `releases/0d0b8885a703`, which sets up briefs on the repository’s own Beads board (openspec `handoff-board-and-goal`). Backup: `config.before61.json`. Build 76 (0.4.3-studio.54, target 36) adds the goal switch and is installed on the Fold8 with its data kept.

Build 77 (0.4.3-studio.55, target 36) is on the Fold8 over build 76 with its data kept (2026-12-24). App only: with the keyboard open the linked agent stands in his name pill (openspec `agent-pill-alignment`). Build 76 was packaged without `assets/runtime-payloads` and `runtime-revision.txt`, which matter only to the phone's own engine; build 77 has them again. `build-studio-release.sh` does not notice when they are missing.

Build 78 (0.4.3-studio.56, target 36) is on the Fold8 over build 77 with its data kept (2026-12-24). App only: the agent is beside the search field in Sessions and speaks in a bubble when there is news, the drawer swipe works in his chat (openspec `agent-beside-search`), and message boxes no longer glow (openspec `composer-without-glow`).

Build 79 (0.4.3-studio.57, target 36) is on the Fold8 over build 78 with its data kept (2026-12-25). App only: search, view and + are in the Sessions top bar, and the agent has the dock at the bottom to himself (openspec `sessions-controls-on-top`).

`com.pi.remote-daemon.roll62` on 4212 runs `releases/28e8fca7e101` (2026-12-25). Backup: `config.before62.json`. With build 79, which has the app half, a chat opened mid-command shows what the command had already printed, and a running command can always be opened (openspec `open-running-commands`). CI builds modern36 only from here on. Two sessions built a build 79 at the same time; the one on the Fold8 is the one with `sessions-controls-on-top`, and it contains both changes. Fetch `main` right before installing on the Fold8.

### The side chat (`/btw`)

`/btw` beside Ext opens a side chat of the chat on screen (openspec `btw-side-chat`): a drawer on a narrow screen, a pane over the live bench on a wide one. It runs in the chat's own SDK host with the chat's model, reads the conversation and the project's files, and can change neither. The pill lights up when it has answered out of sight. `/btw question` in the message box asks it directly, also while Pi works.

The thread is kept as `studio.side` entries in the chat's own file. "Bring back" sends a text the owner has seen and can edit. "Pin for later" creates a Beads issue with the label `pinned` and the status `deferred` on the project's board, so `bd ready` never offers it; `bd list --status=deferred --label=pinned` lists them. Scratch, and projects without a board, ask which project an idea belongs to. Chats on the phone have the side chat without pins.

It needs a daemon with `sdk-host/commands/side.mjs` and an app from build 80; with an older one on either side the pill does not appear. On a test phone, `scripts/idea-lab.ts` answers side questions that contain "pin", "slow" or "look" in its own way.

Released 2026-12-25: `com.pi.remote-daemon.roll63` on 4213 runs `releases/1bb7415490ad`. Backup: `config.before63.json`. The app half is in build 81, already on the Fold8; build 80 was never installed there. Checked right after the deploy: a new `pi-android` chat has the side chat and reads that project's board.

Build 81 (0.4.3-studio.59, target 36) is on the Fold8 over build 79 with its data kept (2026-12-25): the agent is in a pill in Sessions that becomes the message box of his chat (openspec `agent-pill-becomes-composer`), and text passes behind the message box in both chats (openspec `agent-text-behind-composer`). It contains build 80, whose side chat (`/btw`) needs a daemon with the same change.

### Release 3575eb48 rollout (2026-12-25)

`com.pi.remote-daemon.roll64` on 4214 runs `releases/3575eb48ccd9`, the first daemon behind Studio Launcher. Eight idle chats moved within a minute and macOS attributes all of their processes to the launcher. roll49 to roll62 were empty and are retired. The login agent's plist starts through the launcher too; it takes effect at the next login. Backup: `config.before64.json`.

### Release sign-off (2026-12-25)

The Pi package `pi-sign-off` (`~/Code/pi-studio-extensions/packages/pi-sign-off`) gives the owner a checklist after an install or deploy. The app draws it as the `SignOff` card, and the chat stays under "Needs attention" with "N to check" until it is settled (openspec `add-sign-off-card`). Packages can use the same reminder: emit `attention:hold {id, count, text}` and `attention:release {id}` on Pi's event bus.

Once a release is signed off, the chat archives itself when the reply has ended, with ten seconds of Undo (openspec `archive-after-sign-off`). It stays open while the reply asks something, other work is named, the owner wrote again, or a package objects to `chat:closing {chat, keep(why)}`, as `pi-routines` does for an active routine. Needs a daemon from after 2026-12-28.

`com.pi.remote-daemon.roll65` on 4215 runs `releases/7fd5bfa998c9`. Backup: `config.before65.json`. Build 82 (0.4.3-studio.60, target 36) is on the Fold8 over build 81 with its data kept. It also holds the short model names of `c2407fa0`. The package is in `~/.pi/agent/settings.json` (before: `settings.json.before-sign-off`). A chat has the tool once its process starts after that. To check the live service, don't open the workspace `knowledge` through the API: it continues the last Scratch chat.

### Release show-session-work (2026-12-25)

`com.pi.remote-daemon.roll66` on 4216 runs `releases/65b23c24d0c4`. Backup: `config.before66.json`. Build 83 (0.4.3-studio.61, target 36) is on the Fold8 over build 82 with its data kept. Sessions name the spec and bead each Mac chat is on, from `GET /api/v1/work`, and the project list names the chat behind each claimed bead (openspec `show-session-work`). A claim counts when the chat's command or `bd`'s own output names the bead: don't send the output of `bd update --claim` to `/dev/null` when the id is in a variable. `SessionWorkLiveTest` covers the screens against `idea-lab.ts` (`-e ideaLab yes`).

### Release clear-agent-chat (2026-12-25)

`com.pi.remote-daemon.roll67` on 4217 runs `releases/950627a1e841`. Backup: `config.before67.json`. Build 84 (0.4.3-studio.62, target 36) is on the Fold8 over build 83 with its data kept. "Clear chat" is at the end of the agent's page (openspec `clear-agent-chat`).

### Release agent-live-view (2026-12-25)

`com.pi.remote-daemon.roll68` on 4218 runs `releases/411526621917`. Backup: `config.before68.json`. Build 85 (0.4.3-studio.63, target 36) is on the Fold8 over build 84 with its data kept. The agent's screen opens in the app, with control and his requests for help (openspec `agent-live-view`).

### Release live-view-in-chat (2026-12-25)

`com.pi.remote-daemon.roll69` on 4219 runs `releases/3e53adbd080b`. Backup: `config.before69.json`. Build 87 (0.4.3-studio.65, target 36) is on the Fold8 over build 85 with its data kept; build 86 was never installed. While the agent uses his screen, a slim row above the message box shows it live and unfolds (openspec `live-view-in-chat`).

### Release yes-no-card (2026-12-25)

`com.pi.remote-daemon.roll70` on 4220 runs `releases/4b349760e488`. Backup: `config.before70.json`. Build 88 (0.4.3-studio.66, target 36) is on the Fold8 over build 87 with its data kept. A reply that asks a yes or no question ends with an inline card that answers on one tap; the personal agent is taught it too, in version 4 of its cards section (openspec `yes-no-card`).

### Release agent-mail-and-model (2026-12-26)

`com.pi.remote-daemon.roll71` on 4221 runs `releases/f5af4fbf1019`. Backup: `config.before71.json`. `com.pi.remote-daemon.roll72` on 4222 runs `releases/ac63f490c5d5` since later that night, which mends mail cards the Mac's model closed wrongly (backup `config.before72.json`). Build 89 (0.4.3-studio.67, target 36) is on the Fold8 over build 88 with its data kept. The agent has a card for important mail, and the message box in his chat offers a cloud model for one reply (openspec `agent-mail-and-model`). The picker's models are in `~/.config/pi-remote-daemon/agent-models.json`. This release also carries `always-allow-ordinary-tools`.

Build 90 (0.4.3-studio.68, target 36, 2026-12-26) is on the Fold8 over build 89 with its data kept; the daemon is unchanged. "Thinks with" on the agent's page sets the model he always uses. A cloud model set there shows as a small cloud in the message box, without a bar.

### Release goal-card (2026-12-26)

Build 91 (0.4.3-studio.69, target 36) is on the Fold8 over build 90 with its data kept; the daemon is unchanged (roll72). A goal is a line above the message box with its own sheet, cards in the chat and a form (openspec `goal-card`). `goal.get` waits for the next daemon release: until then the phone reads the goal from the loaded part of a chat, so one set further back shows the extension's line or, after reconnecting, nothing until Pi's next message.

`com.pi.remote-daemon.roll73` on 4223 runs `releases/79f1f45e7abd` (backup `config.before73.json`), and build 92 (0.4.3-studio.70, target 36, 2026-12-26) is on the Fold8 over build 91 with its data kept. The next steps on a mail card are written by the agent for each mail; the app adds none.

### Release composer-slash-key (2026-12-26)

Build 93 (0.4.3-studio.71, target 36) is on the Fold8 over build 92 with its data kept; the daemon is unchanged (roll73, which also has `goal.get` for openspec `goal-card`). The `/` key is a `/ Commands` pill that opens every command in a picker over the message box, with its search above the keyboard. The keys of the message box move the cursor again after a workspace change (openspec `composer-slash-key`).

### Release archive-button-countdown (2026-12-26)

Build 94 (0.4.3-studio.72, target 36) is on the Fold8 over build 93 with its data kept; the daemon is unchanged (roll73). "Archive chat" on a finished report leaves the chat at once, without the agent or a question, and the Undo bar counts down ten seconds. Asking in words still confirms, and its Undo stays at five seconds until the next daemon release.

### Release draw-assistant-packages (2026-12-26)

Build 95 (0.4.3-studio.73, target 36) is on the Fold8 over build 94 with its data kept, and `com.pi.remote-daemon.roll76` on 4226 runs `releases/b81ed6cf594c` (backup `config.before76.json`). `pi-spaces`, `pi-outbox`, `pi-routines`, `pi-feed` and `pi-activity` are installed from `~/Code/pi-studio-extensions/packages`; new chats load them (backup `~/.pi/agent/settings.json.before-assistant-packages`; to take one out: `pi remove <path>`). An app before build 95 can't draw their cards. Their data is in `~/.pi/agent/{spaces,outbox,routines,feed,activity}`.

### Release run-assistant-on-pi (2026-12-27)

`com.pi.remote-daemon.roll77` on 4227 runs `releases/56c2ab44f20d` (backup `config.before77.json`), and build 96 (0.4.3-studio.74, target 36) is on the Fold8 over build 95 with its data kept. The owner's assistant is a Pi chat that the daemon always keeps open (openspec `run-assistant-on-pi`). It is switched on by `assistant.json` in the daemon's config folder; without that file the agent's page shows Rakazo as before, so going back needs no other app. Rakazo goes on running next to it until the owner switches.

`com.pi.remote-daemon.roll78` on 4228 runs `releases/a422a10b1c90` (backup `config.before78.json`), and build 97 (0.4.3-studio.75) is on the Fold8 over build 96. The assistant moved to it with the same chat. If its conversation cannot be read it does not start, and the phone says why. Export and import work in chats on the Mac (openspec `export-import-mac-chats`).

Build 98 (0.4.3-studio.76) is on the Fold8 over build 97; the daemon is unchanged (roll78). A step that ends while its chat is loading no longer stays on "running" (openspec `keep-ended-steps`).

Build 99 (0.4.3-studio.77) is on the Fold8 over build 98: the agent has his own screen again, and his chat no longer opens in the coding chat. The daemon stays roll78, with the assistant switched off (`assistant.json` moved to `assistant.off.json`), so Rakazo is behind that screen.

Build 100 (0.4.3-studio.78, tag `studio-100`) is on the Fold8 over build 99, and `com.pi.remote-daemon.roll79` on 4229 runs `releases/cd8294ffb7a0` (backup `config.before79.json`) with the assistant switched on: he is a Pi session behind his own screen (openspec `run-assistant-on-pi` D12). The app went first, because this daemon refuses what an older app sends to him (409): such an app does not say which agent it means.

Build 101 (0.4.3-studio.79, tag `studio-101`) is on the Fold8 over build 100, and `com.pi.remote-daemon.roll80` on 4230 runs `releases/f42da50d95f0`: skills, web search and location for the assistant (`run-assistant-on-pi` D15). `chatWebSearch` became `perplexity` after the switch. A daemon before roll80 refuses that value, so going back means restoring `config.before80.json`, not only starting the older release.

`com.pi.remote-daemon.roll81` on 4231 runs `releases/a8b3b21471bd` (tag `studio-101-roll81`, backup `config.before81.json`): a routine that found nothing new stays out of the assistant's screen. The app stays build 101. To go back one step, restore that backup and start roll80 when no chat is working.

Build 102 (0.4.3-studio.80, tag `studio-102`) is on the Fold8 over build 101: the quiet voice key, and Send and Stop with their names (`quiet-voice-key`). The daemon stayed roll81. Build 103 (0.4.3-studio.81, tag `studio-103`) replaced it the same day: the voice key has the accent colour.

Build 104 (0.4.3-studio.82, tag `studio-104`) is on the Fold8 over build 103, and `com.pi.remote-daemon.roll82` on 4232 runs `releases/f0086d738f03` (backup `config.before82.json`). The assistant uses the packages of `0e1096d51c95`, now with `pi-spaces` and `pi-feed`, and cards on his own screen load and save (openspec `assistant-live-cards`). To go back: `node tools/assistant.ts use 38ace39b678d` in `pi-studio-extensions`, and that config backup with roll81. His packages change at his next start.

Build 105 (0.4.3-studio.83, tag `studio-105`) is on the Fold8 over build 104, and `com.pi.remote-daemon.roll83` on 4233 runs `releases/6d7a722752d8` (backup `config.before83.json`). The assistant uses the packages of `ad4ebdb129f3`. He opens coding sessions in the projects of `assistant-projects.json`, changes his instructions, card rules and settings after a yes, and routines are edited on their card (openspec `assistant-fixes-himself`). To take only the coding sessions away, move `assistant-projects.json` aside; no restart is needed. To go back: `node tools/assistant.ts use 0e1096d51c95`, his instructions from `AGENTS.md.before-self-update`, and that config backup with roll82.

Build 107 (0.4.3-studio.85, tag `studio-107`) is on the Fold8 over build 106, and `com.pi.remote-daemon.roll84` on 4234 runs `releases/e6fac028749f` (backup `config.before84.json`): the sessions that the assistant opens ask only about what cannot be undone or switches off a protection, and permissions in coding chats are cards (openspec `assistant-fixes-himself`, section 6). To go back: build 106, and that config backup with roll83.

Build 108 (0.4.3-studio.86, tag `studio-108`, app only) is on the Fold8 over build 107 with its data kept: Needs attention in Sessions folds into one row that names the latest chat (openspec `fold-needs-attention`). To go back: build 107.

To go back to Rakazo behind that screen: rename `assistant.json` to `assistant.off.json` and restart roll81 when no chat is working. Neither the app nor the daemon has to change. Do not restart an older daemon release next to a newer one: all read their port from the same `config.json`.

Build 111 (0.4.3-studio.89, tag `studio-111`) is on the Fold8 over build 110 with its data kept, and `com.pi.remote-daemon.roll85` on 4235 runs `releases/2728e03e80bc` (backup `config.before85.json`): a worker chat of a handoff has a name from the start, and both chats lead to each other (openspec `link-handoff-chats`). The links are in `~/.pi/agent/studio-handoffs.json`. New chats load `pi-session-naming` from `~/Code/pi-studio-extensions` at 72e732a, which names a chat from its first message. To go back: build 110, and that config backup with roll84.

Released 2026-12-28: `com.pi.remote-daemon.roll90` on 4240 runs `releases/24f6749c89aa` (backup `config.before90.json`), and build 115 (0.4.3-studio.93, target 36) is on the Fold8 over build 114 with its data kept. Both are built from the branch `release/fold-text`: build 114 plus openspec `fold-text-under-cards`. What reached `main` between build 114 and this one (files for the assistant, the feed, the canvas) is not in it and waits for its own release.

## Changes and the build line

In Studio, open **Changes** next to Sessions. **Open** follows each change once, from plan through installation. **Needs you** narrows that line to questions and checks you can try, not unread replies or routine builds. Questions and approvals can come earlier; sign-off belongs at Installed, after every required target is verified. A Mac-only change does not invalidate a phone install. For assistant extensions, Changes checks the running assistant’s active tool sources against the package copy and the change’s commits, not a configured path or an open checklist. Direct activation needs no APK. Opening a fresh view clears the new-request dot, not the request. Choose a change for its evidence, documents, issues and chats. Back from a linked chat returns here. **Closed** is for verified closeouts; an archive with missing evidence is still open. Tree is in the Sessions menu. Feed keeps its own dot. Older Mac services show the original build controls inside Changes without inventing history.

This replaces the placement in `show-builds-in-line`, `send-ready-builds`, `keep-builds-card` and the earlier `add-feed` tab order. `find-finished-work` still discovers work but `build-from-main` takes precedence: after landing, run `node tools/build-line.mjs ready`. Only eligible changes on main can be selected. Ticking several in one project sends **one** build request. Signing includes *all* of latest main, not a subset. Joining the line (`join`) requires approval; building and signing do not authorize installation or rollout. Use `list`, `leave [id]` or `forget` as before. The queue and last signed build remain in `build-line.json`. A dead process is not a completed build.

### Evidence and compatibility

The release script records a verified signed build and APK digest. **After a separately authorized installation**, run `node tools/record-studio-install.mjs` from this repository. It only reads the intended device's installed package and verifies the exact APK against the journal. No emulator, test device, build number or signing event is installation evidence. The rollout script records daemon activation after switching the listener and login link. Reversals are new receipts, not edits to history.

Other projects can call `recordRelease(agentDir, receipt)` in `pi-remote-daemon/src/release-history.ts`. It locks and atomically updates `release-history.json` (v1, ordered events) beside the queue. Supply a unique retry-stable `id`, canonical main checkout path `project`, full Git `commit`, millisecond `at`, display `label`, and `target`: `build`, `phone`, `daemon`, `direct` or explicitly `none` (no release required). Set `failed: true` for a failed attempt. Declare required installed targets in `requires`, e.g. `["direct"]`, and `noCheck: true` only when sign-off is not applicable. Optional `changes` lists exact OpenSpec names; `parts`, `chat` and `digest` preserve selected work, session file and artifact identity. Do not set a target receipt until verified. Missing integrations remain unknown.

Authenticated GET `/api/v1/changes` accepts `scope=open|needs|closed`, `project`, `q`, and `offset` (100 results). Respect `loading`, `revision` and project errors. GET `/api/v1/changes/:id` returns detail with 40 chats per offset page. Use `?doc=` with a listed document name for a confined read (256 KiB maximum). The older build and bench contracts are unchanged.

To see it on an emulator without the Mac's accounts, run `node pi-remote-daemon/scripts/builds-lab.ts 4199`, `adb reverse` 4199 and 4200, pair a debug build with workspace `repo:other` through `StudioPairingTest`, and run `BuildsLiveTest` with `-e buildsLab yes`.

Released 2026-12-28: build 116 (0.4.3-studio.94, tag `studio-116`) is on the Fold8 over build 115 with its data kept, and `com.pi.remote-daemon.roll91` on 4241 runs `releases/2476ca22751d` (backup `config.before91.json`). Both are built from `release/builds-in-line`: build 115 plus openspec `show-builds-in-line`. A release branch has to be merged back into `main`, or the next release from `main` is refused for lacking it. To go back: build 115, and that config backup with roll90.

Released 2026-12-28: build 120 (0.4.3-studio.98, tag `studio-120`) is on the Fold8 over build 119 with its data kept, and `com.pi.remote-daemon.roll94` on 4244 runs `releases/21dc2f1b8b54` (backup `config.before94.json`). Both are built from `release/ready-builds`: build 119 plus openspec `send-ready-builds`. To go back: build 119, and that config backup with roll93.

Released 2026-12-28: build 121 (0.4.3-studio.99, tag `studio-121`) is on the Fold8 over build 120 with its data kept, and `com.pi.remote-daemon.roll95` on 4245 runs `releases/79a6ae2614cf` (backup `config.before95.json`). Both are exactly `main` at 79a6ae26, the first release made that way (openspec `build-from-main`). It also has 7b78bb0b, which the five rollouts before it lacked. 28 empty daemons were stopped before it. `pi-mainline` is in `~/.pi/agent/settings.json` (backup `settings.json.before-mainline`). To go back: build 120, and that config backup with roll94.

Released 2026-12-28: build 123 (0.4.3-studio.101, tag `studio-123`) is on the Fold8 over build 122 with its data kept, and `com.pi.remote-daemon.roll97` on 4247 runs `releases/24acb896e31c` (backup `config.before97.json`). Both are exactly `main` at 24acb896: build 122 plus openspec `keep-builds-card` and the search for finished work (pia-dpi). To go back: build 122, and that config backup with roll96.

`tools/fetch-runtime.mjs` needs `dpkg-deb`, which this Mac lacks. A new worktree takes the ignored files under `app/src/main/assets/runtime*` and `app/src/main/jniLibs` from the worktree of the last release (pia-xeq.3).

Released 2026-12-28: build 122 (0.4.3-studio.100, tag `studio-122`) is on the Fold8 over build 121 with its data kept, and `com.pi.remote-daemon.roll96` on 4246 runs `releases/3bdd2fad33aa` (backup `config.before96.json`). Both are exactly `main` at 3bdd2fad. It has the gallery Made for you (openspec `made-things-gallery`). To go back: build 121, and that config backup with roll95.

## Made for you

The round button at the top right of the assistant's chat opens everything he and his specialists made (openspec `made-things-gallery`). The daemon reads it from `~/.pi/assistant/agent/spaces` and his chat files (`pi-remote-daemon/src/made.ts`) and writes only `assistant/made.json`: names, pins and archived marks of the owner. The phone takes the previews itself and keeps them in its cache. For the lab: `LAB_MADE` in `idea-lab.ts`.

## The feed

Sessions has a view **Feed** when the Mac has an assistant of its own (openspec `add-feed`). `pi-feed` in the assistant's process keeps and fills it, and shows the ideas of coding chats too; the app asks with `feedLoad`, `feedSet`, `feedPrefs` and `feedFill` over `/api/v1/agent/card/call`. Nothing is fetched before the owner has confirmed his interests. Then it looks at 7, 10, 13, 16 and 19 o'clock. The files are in `~/.pi/assistant/agent/feed`; `settings.json` there has the last error.

To try it with a real model and search, run `pi-remote-daemon/scripts/assistant-lab.ts` with `ASSISTANT_WEB=perplexity ASSISTANT_COMPUTER=off`, pair a debug build with workspace `repo:reader` through `StudioPairingTest`, and run `FeedLiveTest` with `-e wholeApp yes`.

Released 2026-12-28: build 117 (0.4.3-studio.95, tag `studio-117`) is on the Fold8 over build 116 with its data kept, `com.pi.remote-daemon.roll92` on 4242 runs `releases/0715f481369e` (backup `config.before92.json`), and the assistant uses packages `f93d19d5bf75` (before: `8eec34fb6d00`). App and daemon are built from `release/feed`: build 116 plus openspec `add-feed`. To go back: build 116, that config backup with roll91, and `node tools/assistant.ts use 8eec34fb6d00` in `pi-studio-extensions`.

## Glass over the canvas

Released 2026-12-28: build 118 (0.4.3-studio.96, tag `studio-118`) is on the Fold8 over build 117 with its data kept. It is built from `release/canvas-glass`: build 117 plus openspec `canvas-glass-and-picker`, app only, so the daemon stays at roll92. To go back: build 117.

## Build 119

Released 2026-12-28: build 119 (0.4.3-studio.97, tag `studio-119`) is on the Fold8 over build 118 with its data kept, `com.pi.remote-daemon.roll93` on 4243 runs `releases/e43d42cafe4d` (backup `config.before93.json`), and the assistant uses packages `e689e870a8f4` (before: `f93d19d5bf75`). Holding a message opens its blocks and quotes look like quotes in the message box (openspec `block-select-and-composer-quotes`), files can be attached for the assistant (openspec `assistant-attachments`), and cards of the crew keep their buttons (pia-byz). App and daemon are built from `release/attachments-and-quotes`: builds 117 and 118 plus only these. To go back: build 118, that config backup with roll92, and `node tools/assistant.ts use f93d19d5bf75` in `pi-studio-extensions`.

Released 2026-12-28: build 124 (0.4.3-studio.102, tag `studio-124`) is on the Fold8 over build 123 with its data kept, and `com.pi.remote-daemon.roll98` on 4248 runs `releases/6db1bfdf0eb7` (backup `config.before98.json`). It has the card of the coding sessions (openspec `coding-sessions-card`). Their records are now in `coding-work.json`; what older daemons write to `coding-sessions.json` is taken over from there. To go back: build 123, and that config backup with roll97; an older daemon does not see sessions opened since. A new worktree lacks the files of the phone's own engine, and `tools/fetch-runtime.mjs` needs `dpkg-deb`: copy `assets/runtime`, `assets/runtime-payloads`, `assets/runtime-revision.txt` and `jniLibs` from the worktree of the build before.

## Answering a checklist in Changes

A change that waits for the owner has a **Sign off** button that unfolds its checklist (openspec `answer-checks-in-changes`). `POST /api/v1/changes/:id/answer` reads the checklist again and puts the answer into the chat that asked, as its card would. To try it, run `node pi-remote-daemon/scripts/checks-lab.ts 4199`, `adb reverse` 4199 and 4200, pair with `repo:other` through `StudioPairingTest`, and run `ChecksLiveTest` with `-e checksLab yes`.

Released 2026-12-28: build 126 (0.4.3-studio.104, tag `studio-126`) is on the Fold8 over build 125 with its data kept, and `com.pi.remote-daemon.roll101` on 4251 runs `releases/597d537f3145` (backup `config.before101.json`). Both are main at that commit. To go back: build 125, and that config backup with roll100.

Released 2026-12-28, Mac only: `com.pi.remote-daemon.roll102` on 4252 runs `releases/4e5fd09f926a` (backup `config.before102.json`). An answer from Changes now also reaches a chat on an older daemon. The phone stays on build 126. To go back: that config backup with roll101.

Released 2026-12-28, Mac only: `com.pi.remote-daemon.roll103` on 4253 runs `releases/d22ab154bb78` (backup `config.before103.json`), main at that commit. A signed-off chat archives itself (openspec `archive-after-sign-off`); checked with the released code and the real packages in a sandbox. roll100 and roll101 are retired. To go back: that config backup with roll102.

## Coding sessions of the assistant

They stand in a card on top of the list in Coding, and nothing about them goes into the assistant's chat (openspec `coding-updates-in-coding`). The rows come as `coding` with the attention list. A session that waits notifies as its own chat; finished ones are quiet. The assistant reads the latest full report with `coding_session status`. To try it, run `LAB_ASSISTANT=1 LAB_PACKAGES=<pi-studio-extensions>/packages LAB_BOARD=<a rendered board> node pi-remote-daemon/scripts/idea-lab.ts 4199`, `adb reverse` 4199, pair with `repo:reader` through `StudioPairingTest`, and run `AssistantSessionLiveTest` with `-e wholeApp yes`.

Released 2026-12-29: build 132 (0.4.3-studio.110, tag `studio-132`) is on the Fold8 over build 131 with its data kept, and `com.pi.remote-daemon.roll106` on 4256 runs `releases/bdb4d196a6b8` (backup `config.before106.json`). Both are main at that commit. roll104 is retired. To go back: build 131, and that config backup with roll105.

Released 2026-12-29, Mac only: `com.pi.remote-daemon.roll107` on 4257 runs `releases/3d9604c2717a` (backup `config.before107.json`), main at that commit, and the assistant uses packages `b110130c7e71` (before: `ab25865e6b35`). A full daemon makes room for the chats of the older one, and replies of the assistant wait until a session can take them (openspec `reach-chats-on-older-daemons`). The phone stays on build 132. To go back: that config backup with roll106, and `node tools/assistant.ts use ab25865e6b35` in `pi-studio-extensions`.

Released 2026-12-29: build 133 (0.4.3-studio.111, tag `studio-133`) is on the Fold8 over build 132 with its data kept, and `com.pi.remote-daemon.roll108` on 4258 runs `releases/3ebc8ab2bf95` (backup `config.before108.json`). Both are main at that commit. A coding session is one line in the assistant's chat, the two talk by themselves, and the coding chat shows it with Pause (openspec `quiet-coding-handoffs`). The guard no longer asks about the Galaxy A35. roll105 and roll106 are retired. To try it, run the lab as above, say "puzzle", and run `AssistantTalkLiveTest` with `-e wholeApp yes`. To go back: build 132, and that config backup with roll107.

Released 2026-12-29, app only: build 136 (0.4.3-studio.114, tag `studio-136`) is on the Fold8 over build 135 with its data kept. Names are centred in the folder picker (openspec `centre-card-group-rows`), and a sent message shows once in the assistant's chat (openspec `show-sent-message-once`). To go back: build 135.

Released 2026-12-29, app only: build 137 (0.4.3-studio.115, tag `studio-137`) is on the Fold8 over build 136 with its data kept. A reply in the main chat flows in letter by letter at a calm pace (openspec `calm-streaming-text`). To go back: build 136.

Released 2026-12-29, app only: build 138 (0.4.3-studio.116, tag `studio-138`) is on the Fold8 over build 137 with its data kept. The calm streaming text now also covers the assistant’s chat, his team’s and the side chat. To go back: build 137.

Released 2026-12-29: build 139 (0.4.3-studio.117, tag `studio-139`, main at e8e1f46b) is on the Fold8 over build 138 with its data kept. A chat started from the Sessions list goes to Scratch unless a project is chosen (openspec `start-bar-scratch`), and the assistant's cards have Undo and pictures (openspec `assistant-made-elements`, 2.4 and 2.5). The Mac side of the cards is in `com.pi.remote-daemon.roll111` on 4261, `releases/4fb827711279` (backup `config.before111.json`), rolled out by another session before the install; build 139 was checked against it. To go back: build 138.

Released 2026-12-29: build 140 (0.4.3-studio.118, tag `studio-140`) is on the Fold8 over build 138 with its data kept, and `com.pi.remote-daemon.roll111` on 4261 runs `releases/4fb827711279` (backup `config.before111.json`). The assistant changes what his crew is told, with a trial and undo (openspec `amend-crew-instructions`); specialists show his element cards and look up photos, which needs `pi-elements` and `pi-spaces` from pi-studio-extensions `eced77eb` or later: older ones do not know that they are only lent. A handover is a short card that unfolds (`short-handoff-card`), and a choice card keeps what was picked. It also has what build 139 was made for (Scratch from Sessions, Undo under a changed card), pinned model tiles, calmer working lines and centred fields. To go back: build 138 with roll110 and that config backup.

Released 2026-12-29: build 141 (0.4.3-studio.119) is on the Fold8 over build 140 with its data kept, and `com.pi.remote-daemon.roll112` on 4262 runs `releases/e4789c0bf45b` (backup `config.before112.json`). The Builds card says why a branch is not on main, and once a minute the daemon looks whether the issues that a branch waits for are closed; then it tells its chat to land it (openspec `settle-finished-branches` in pi-studio-extensions; `src/branch-hold.ts`; what was told is in `~/.pi/agent/branch-waits.json`). The reasons come from `pi-mainline`, action `hold`. To go back: build 140 with roll111 and that config backup.

Released 2026-12-29: build 142 (0.4.3-studio.120, tag `studio-142`, main at 90588211) is on the Fold8 over build 141 with its data kept. App only; the daemon is unchanged. All small menus are the rebuilt `PiMenu` (openspec `shared-menu`): icons, a tinted current choice, rows of 48 dp, a fade where a long one goes on, and a place clear of the button or bar they belong to. To go back: build 141.

Released 2026-12-29: build 143 (0.4.3-studio.121, tag `studio-143`, main at 84bc7640) is on the Fold8 over build 142 with its data kept. App only; the daemon is unchanged. In the chat's model picker every logo stands on the same plate, evened out by `PiLogoFits`, which `tools/build-provider-icons.mjs` writes; the service's badge sits on the plate's corner (openspec `pinned-model-tiles`). Unpin uses `PiMenu`. To go back: build 142.

Released 2026-12-29: build 145 (tag `studio-145`) is on the Fold8 over build 144 with its data kept, and `com.pi.remote-daemon.roll114` runs `releases/27a4be04`. Whoever answers has the word, in one shared thread (openspec `one-room`): the state is in `assistant/room.json`, and only an app that sends `X-Pi-Room: 1` can give it to anybody. Build 144 before it brought the crew into a row beside the assistant (`crew-in-the-row`, roll113). To go back: build 144, which talks with the assistant alone also on the new daemon.

Released 2026-12-29: build 146 (0.4.3-studio.124, tag `studio-146`, main at ca8adf70) is on the Fold8 over build 145 with its data kept, and `com.pi.remote-daemon.roll115` on 4265 runs `releases/ca8adf701f47` (backup `config.before115.json`). Pictures in the assistant's cards load by themselves when a web tool returned their address; the daemon fetches them at `GET /api/v1/agent/picture` and keeps them in `<agentDir>/studio-pictures` (openspec `load-card-pictures`). Elements have the block `Link`, which opens a web page (openspec `open-links-from-elements`); it is used once `pi-elements` knows it. Also the jobs card. To go back: build 145 and roll114.

Released 2026-12-29: build 147 (0.4.3-studio.125, tag `studio-147`, main at 38b481fb) is on the Fold8 over build 146 with its data kept. App only; the daemon is unchanged. The coding sessions card has the compact button and the flat frame (`slimGroupSegment`) of the builds card and the session lists (openspec `coding-card-buttons`). A checkout that never made a release lacks the ignored engine files: they were copied from the main checkout (same `runtime.lock.json`). To go back: build 146.

Released 2026-12-30: `com.pi.remote-daemon.roll116` on 4266 runs `releases/392f8557a2a1` (backup `config.before116.json`), and the assistant uses the package copy `3a5771f3ecc0`. The app stays at build 147. A specialist can ask in the shared thread for an order or a booking; the assistant's process carries it out once (openspec `crew-acts`, record `assistant/crew-acts.json`). Mail and calendar entries are built in and off: they need `mail.send` and `calendar` in the assistant's `access.json`. Nothing had been bought through the real Link at the release. To go back: `rollout.sh deploy 38b481fb --older` and `node tools/assistant.ts use <earlier copy>` in pi-studio-extensions.

Released 2026-12-30: build 148 (0.4.3-studio.126, tag `studio-148`, main at 8aafddf0) is on the Fold8 over build 147 with its data kept. App only. The main buttons of the coding sessions card, Builds and Feed have no glow, which was cut at a divider: `PiPrimaryButton(glow = false)` has the surface of the send button (openspec `coding-card-buttons`). To go back: build 147.

Released 2026-12-30: build 149 (0.4.3-studio.127, tag `studio-149`, main at 12fa4db8) is on the Fold8 over build 148 with its data kept, and `com.pi.remote-daemon.roll117` on 4267 runs `releases/12fa4db8`. The top of the assistant's chat shows only the agent that the owner is with; the rest are in the Team icon, and whoever has something comes out of it (openspec `mocks-are-specs`, boards `team-stack` revision 8 and `pronouns` revision 2, differences in `parity.json`). All chats have one softer upper edge, `PiChatEdge`. Pronouns are in `crew/team.json`; Tilly and Della are she. An older daemon drops them when it writes that file. To go back: build 148 and `rollout.sh deploy 8aafddf0 --older`.

Released 2026-12-30: build 151 (0.4.3-studio.129, tag `studio-151`, main at 2ef61b13) is on the Fold8 over build 150 with its data kept. App only; the daemon is unchanged. The words on the assistant's plate move from step to step and its width follows, and it has no outline while he works (`NamePlate`, openspec `smooth-agent-steps`). To go back: build 150.

Released 2026-12-30: build 152 (0.4.3-studio.130, tag `studio-152`, main at d8966845) is on the Fold8 over build 151 with its data kept. App only; the daemon is unchanged. A note from Pi or an extension no longer ends the empty chat: the project row stays until the first message, with the notes above it (`chatNotStarted`, `WelcomePieces`, openspec `notices-keep-the-welcome`). To go back: build 151.

Released 2026-12-30: build 153 (0.4.3-studio.131, tag `studio-153`, main at cba70ca6) is on the Fold8 over build 152 with its data kept, and `com.pi.remote-daemon.roll120` on 4270 runs `releases/cba70ca62a8e` (backup `config.before120.json`). Jobs have one line and `+N` opens the recent ones; `job.ended` is a quiet mark; one attachment strip and one soft lower fade (`PiDockScrim`) in Sessions, coding chats and the assistant's chat (openspec `one-job-line`, board `jobs-line-soft-fade` revision 8). The assistant's computer preview hides when idle and can be minimized (openspec `tuck-agent-computer`; this needs the new daemon). To go back: build 152 and `rollout.sh deploy fcdd135e --older`.

Released 2026-12-30: build 154 (0.4.3-studio.132, tag `studio-154`, main at 784a76de) is on the Fold8 over build 153 with its data kept, and `com.pi.remote-daemon.roll121` on 4271 runs `releases/375f57524070` (backup `config.before121.json`; the commits after it touch tests and notes only). The assistant's packages are the copy `e2c4327c0106`, before it `05ce0e27bb59`. A card in a message opens another chat, and Back returns to it (chat-cards).

## Research

The middle tab (openspec `add-research-tab`, board `research-tab` revision 7). It has a session and a connection of its own (`SessionPlace.Research`), pinned to the workspace `knowledge`, so Scratch's folder and chats are Research's. The daemon keeps one empty session ready (`research-spare.ts`) and says which levels there are (`research-levels.ts`). Save to notes writes to `Resources/Research` in the vault. To try it, run `LAB_RESEARCH=1 node pi-remote-daemon/scripts/idea-lab.ts 4217`, `adb reverse` 4217, pair with `repo:pi-android` through `StudioPairingTest`, and run `ResearchLiveTest` with `-e ideaLab yes`. `ResearchBoardTest` draws the board's screens.

Released 2026-12-31: build 156 (0.4.3-studio.134, tag `studio-156`, main at 8f64da26) is on the Fold8 over build 155 with its data kept, and `com.pi.remote-daemon.roll124` on 4274 runs `releases/8f64da263826` (backup `config.before124.json`). roll122 is retired. To go back: build 155 and `rollout.sh deploy 283e497b --older`.

Released 2026-12-31: build 157 (0.4.3-studio.135, tag `studio-157`, main at 5c2b26de) is on the Fold8 over build 156 with its data kept. The daemon is unchanged (roll124). Research lies on dot paper (openspec `dot-paper-research`, board `research-etched` revision 4, direction `c`): `PiDotPaper.kt` draws it for Research and for the canvas of design boards. To go back: build 156.

Released 2026-12-31: build 158 (0.4.3-studio.136, tag `studio-158`, main at 92844df2) is on the Fold8 over build 157 with its data kept. App only; the daemon stays at roll124. The list of Research is plain and only its chat has the dots, the tabs at the side fade out below the status bar (openspec `research-page-touches`), and holding Coding opens the five most recent sessions, beside the tabs when they stand at the side (openspec `coding-recent`). To go back: build 157.

Released 2026-12-31: build 159 (0.4.3-studio.137, tag `studio-159`, main at 30f845ea) is on the Fold8 over build 158 with its data kept. App only. Folded, the list of Research lies on dot paper too; beside the chat it stays plain. To go back: build 158.

Released 2026-12-31: `com.pi.remote-daemon.roll125` on 4275 runs `releases/155d29dd9260` (backup `config.before125.json`); roll123 is retired and two chats finish on roll124. The app is unchanged. Research looks at how its sources picture a question and draws its answers in that form (openspec `research-draws-what-it-needs`, `research-views.ts`), and slips in a drawn view are mended before the app gets it (`mendViews`). To go back: `rollout.sh deploy 8f64da26 --older`.

Released 2026-12-31: build 163 (0.4.3-studio.141, tag `studio-163`, main at 9b2be8d8) is on the Fold8 over build 162 with its data kept, and `com.pi.remote-daemon.roll127` on 4277 runs `releases/9b2be8d8f394` (backup `config.before127.json`); chats finish on roll125 and roll126. Changes is a board of four stages with sign-off on the card, and Sessions is Working now above one Recent list (openspec `build-changes-kanban`, board `changes-kanban` revision 11). To go back: build 162, and that config backup with roll126.

Released 2026-12-31, Mac only: the assistant uses the package copy `681bf4d0afb2` (before: `e2c4327c0106`). What a request needs on the way is not asked about, such as opening a sign-in page, filling the login he named and sending the code; he is asked at the button that costs money (openspec `one-question-per-task` in `pi-studio-extensions`). The shared profile and the adaptive feed are in the copy and stay off until the service supports them. To go back: `node tools/assistant.ts use e2c4327c0106` in `pi-studio-extensions`; it counts from his next start.

Released 2026-12-31: build 164 (0.4.3-studio.142, tag `studio-164`, main at 9054d412) is on the Fold8 over build 163 with its data kept. App only; the daemon stays at roll127. While a chat works, Steer is the button other apps find as "Send" (openspec `steer-is-send`). To go back: build 163.

Released 2026-12-31: build 165 (0.4.3-studio.143, tag `studio-165`, main at 4e3e908c) is on the Fold8 over build 164 with its data kept. App only. On the cover the Sessions drawer leaves the sideways swipes of Changes to the board (pia-me9a). To go back: build 164.

Released 2027-01-01: build 166 (0.4.3-studio.144, tag `studio-166`, main at 1ba53f5f) is on the Fold8 over build 165 with its data kept, and right after it the daemon as roll128 on 4278 (release `1ba53f5f3748`). Research composes charts from ready parts, has pages drawn by two models with a third that chooses, and keeps what the owner liked and did not like about them (openspec `graphics-library`). The order matters: build 165 and older cannot draw these charts. To go back: the daemon first (`config.before128.json`, roll127), then build 165.

Released 2027-01-01: `com.pi.remote-daemon.roll129` on 4279 runs `releases/4953a8c17139` (backup `config.before129.json`); three chats finish on roll128. The app is unchanged (build 166). Changes puts real work in its stage: landings that ran as jobs count as tested, and a missing test record holds nothing back. Before, all 675 changes stood under In progress. To go back: `rollout.sh deploy 1ba53f5f --older`.

Released 2027-01-01: build 167 (0.4.3-studio.145, tag `studio-167`, main at d824a68d) is on the Fold8 over build 166 with its data kept, and `com.pi.remote-daemon.roll131` on 4281 runs `releases/d824a68d60c3` (backup `config.before131.json`). Get checklist in Changes answers at once, and the app leaves it to the Mac what is Deployed (pia-d1kz). roll130 before it: work that is live everywhere does not wait for an app build. To go back: build 166 and `rollout.sh deploy 7f93462b --older`.

Released 2027-01-01: build 168 (0.4.3-studio.146, tag `studio-168`, main at 34316b65) is on the Fold8 over build 167 with its data kept, and right after it the daemon as roll132 on 4282 (release `34316b65ecd4`, backup `config.before132.json`). Research draws a small page while he watches, in about a minute after the lookup: one idea, one screen, at most 30 words, one designer; what collides is moved apart in the page that stands there (openspec `graphics-library` D15 to D17, board `research-live`). A phone with an older build sees only the finished page. To go back: the daemon first (roll131), then build 167.

Released 2027-01-01: `com.pi.remote-daemon.roll133` on 4283 runs `releases/3fd2d77b6451` (backup `config.before133.json`). The app is unchanged (build 168). Astra draws Research's pages in OpenAI's fast lane, which counts twice against the ChatGPT allowance: four questions were finished 44 to 62 s after they were asked, before 72 to 103 s. To go back: roll132.

Released 2027-01-01: build 169 (0.4.3-studio.147, tag `studio-169`, main at 129ecb96) is on the Fold8 over build 168 with its data kept, and right after it the daemon as roll134 on 4284 (release `129ecb96092f`, backup `config.before134.json`). Comparisons, charts, flows, sketches and free drawings have his thumbs in their title line in every chat but those with the crew's specialists; one library for all, and a new chat is told at its start what he liked and did not like (openspec `graphics-library` D19, D20, board `thumbs-elsewhere`). While the line of a card is open the round buttons step aside and the message box is small. To go back: the daemon first (roll133), then build 168.

Released 2027-01-01: build 170 (0.4.3-studio.148, tag `studio-170`, main at 2384d0c7) is on the Fold8 over build 169 with its data kept. App only; the daemon stays roll134. Feed has a search bar where the other pages have their message box, made of its parts, and Send of the new-chat bar is named Send for accessibility (openspec `feed-search-bar`). To go back: build 169.

Released 2027-01-01: `com.pi.remote-daemon.roll135` on 4285 runs `releases/f95f9e99c70d` (backup `config.before135.json`). No app build goes with it. Research and the assistant have a tool `weather` that asks every service at once and fills in the owner's weather card (openspec `weather-in-one-step`): Tucson tomorrow in 4.3 s, before 37 s. To go back: roll134.

Released 2027-01-01: build 171 (0.4.3-studio.149, tag `studio-171`, main at 30ce89e1) is on the Fold8 over build 170 with its data kept. App only; no daemon goes with it. Artifacts has its search in the same bar at the bottom as Feed (`PiSearchDock`), and finds names at once (openspec `artifacts-search-bar`). To go back: build 170.

Released 2027-01-01: build 172 (0.4.3-studio.150, tag `studio-172`, main at 8d08d26a) is on the Fold8 over build 171 with its data kept, and `com.pi.remote-daemon.roll136` on 4286 runs `releases/8d08d26ab8da` (backup `config.before136.json`). In Research a chart is drawn while its call is written, with the short answer before it; the view stays with the chart, and a curve gets its color once. A page in a chat has no scrollbars, which had looked like a gap above its strip. The words of a point never lie on its curve. Writing about a thumb, the view no longer jumps away from the line (openspec `graphics-library` D21 to D24). To go back: build 171 and roll135.

Released 2027-01-01, Mac only: the assistant uses the package copy `3207194880e4` (before: `681bf4d0afb2`). The feed adds up to five stories an update and twenty a day, a page may return with a later story, and `log` in the feed's `settings.json` counts why choices were left out (openspec `fuller-feed` in `pi-studio-extensions`). Also in the copy: galleries in one call and faster picture searches (`pi-spaces`), and the button that starts a paid plan in `pi-wallet`. To go back: `node tools/assistant.ts use 681bf4d0afb2` in `pi-studio-extensions`; it counts from his next start.

Released 2027-01-01: build 173 (0.4.3-studio.151, tag `studio-173`, main at ad0bff7c) is on the Fold8 over build 172 with its data kept, `com.pi.remote-daemon.roll137` on 4287 runs `releases/ad0bff7c3d97` (backup `config.before137.json`), and the assistant uses the package copy `a0fa78b36d26`. Questions about requests are cards made from the request itself: rows, ticks for several, the exact request in a fold, and one line once answered (openspec `draw-readable-approvals`). To go back: build 172, roll136 and `node tools/assistant.ts use 3207194880e4` in pi-studio-extensions.

Released 2027-01-01: build 174 (0.4.3-studio.152, tag `studio-174`, main at 480f1122) is on the Fold8 over build 173 with its data kept. App only; the daemon stays roll137. Feed and Artifacts have one floating pill with title, filters and, in Feed, how many items he has not seen; the page runs up behind it as in the chats (openspec `floating-page-headers`, board `floating-page-headers` revision 4, direction `d`). Their goldens have to be recorded from this release. To go back: build 173.

Released 2027-01-01: build 175 (0.4.3-studio.153, tag `studio-175`, main at 818040ef) is on the Fold8 over build 174 with its data kept. App only; the daemon stays roll137. The list of Research has the floating pill, says how many questions are still being looked up, and counts answers he has not opened, with a dot in their rows (openspec `research-floating-header`, board `research-floating-header` revision 2, direction `a`). Its goldens have to be recorded from this release. To go back: build 174.

Released 2027-01-01: build 176 (0.4.3-studio.154, tag `studio-176`, main at 24493d79) is on the Fold8 over build 175 with its data kept. App only; the daemon stays roll137. A saved item of Feed has a filled bookmark in the accent colour, without a surface behind it (openspec `filled-bookmark`). To go back: build 175.

Released 2027-01-01: build 177 (0.4.3-studio.155, tag `studio-177`, main at d4b6095f) is on the Fold8 over build 176 with its data kept, `com.pi.remote-daemon.roll138` on 4288 runs `releases/d4b6095f842b` (backup `config.before138.json`), and the assistant uses the package copy `60904d7693a1`. Commands, pages, presses, sign-ins and connection proposals ask with cards as well, with their lasting answer as a third button. To go back: build 176, roll137 and `node tools/assistant.ts use a0fa78b36d26` in pi-studio-extensions.

## Releases follow main (2027-01-01)

`com.pi.deploy` (`~/Library/LaunchAgents/com.pi.deploy.plist`; not through Studio Launcher, whose Full Disk Access it must not have) runs `tools/deploy.mjs watch` from its own checkout `.worktrees/deploy` (openspec `live-from-main`). It makes the releases that are noted one by one above; from here on the tags `studio-N`, `release-history.json` and its log say what went out when. State, log and the last signed apps are in `~/.local/state/pi-deploy`.

```sh
node tools/deploy.mjs status            # what is live, what goes on, what failed and why
node tools/deploy.mjs wait [commit]     # ends when that landing is live, or says why not
node tools/deploy.mjs pause | resume
node tools/deploy.mjs back              # the daemon before this one; for the app: git revert, and land
node tools/deploy.mjs install-agent [checkout with the engine files]
```

Build numbers come from the last `studio-N` tag. `dpkg-deb` is missing on this Mac, so the phone's own engine is copied from a checkout that has made a release; after a change of `runtime.lock.json` put the new files into `.worktrees/deploy`.
