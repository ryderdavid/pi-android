# Pi Studio on macOS and Android

This fork uses Pi SDK 1.10.0, Node 24 and the upstream SDK host. Studio runs tools with the logged-in macOS account’s access. Pair only trusted devices. Workspace selection sets the working directory and confines file-browser requests. A terminal or coding agent can access other resources available to the Mac account.

## Mac Studio

Use the pinned SDK in ~/.local/lib/node_modules/@earendil-works/pi-coding-agent and configure provider access through Pi. The existing Pi agent directory is shared with the daemon. Leave existing sessions, services and Tailscale routes in place.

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

Setup creates ~/.config/pi-remote-daemon/config.json with mode 0600, using ~/Code and ~/.pi/knowledge by default. It refuses to replace an existing config. The LaunchAgent references this checkout and the absolute Node binary. Keep both paths stable. Verify the HTTPS port is unused before adding a new Serve listener. This Studio already has port 8455 configured.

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
2. Enter the Studio HTTPS origin including port 8455. Transfer the private bearerToken from the local config directly to the masked field on the trusted device. Keep it out of logs, shell arguments, screenshots and chat.
3. Choose **List workspaces** and select a project. The selection persists across restarts. Check the Mac Studio header before working.
4. In Project & Files, open the target selector to switch workspace or choose **Use local device**. Finish any active turn first. Settings → Engine & Runtime controls the independent Ubuntu and native Termux installations. Ubuntu ships in the APK. Termux requires a network connection for first install.
5. Verify the execution target with `!uname -s`. The Mac returns Darwin and local execution returns Linux. Android saves the paired profile using a Keystore key and retains a session reference per endpoint and workspace.

## Signing a sideload28 release on the Mac

The first private build uses `bash tools/build-studio-release.sh --init`. This Studio already has a signing identity. On subsequent builds run `bash tools/build-studio-release.sh`. Keep the private signing directory ~/.config/pi-studio-signing owner-only and back it up securely outside source control. Losing the key prevents in-place upgrades. Each build creates a temporary PKCS#12 for Gradle, verifies the signer fingerprint, package ID, target SDK, runtime payloads and native terminal helper, then removes the temporary keystore. The signed output is app/build/outputs/apk/release/app-release.apk.

The in-app upstream update channel is for the original package. Install only builds signed with this fork's private identity. Do not replace the existing app.pi install or copy its private settings.

## Recovery and operations

An ordinary disconnect reconnects with the last received envelope sequence. If the history window expires, the client requests an SDK snapshot. An Android process restart uses the saved session reference and a fresh snapshot. If the daemon has restarted, Pi can reopen recent persisted history. Unsaved running turns do not survive termination of the daemon.

Use `launchctl print gui/$(id -u)/com.pi.remote-daemon` to check service status. Review the private daemon directory’s stderr.log locally if the process exits. Never paste its contents without checking for private data. To stop only this service, allow active turns to finish and then use `launchctl bootout gui/$(id -u)/com.pi.remote-daemon`. Disable only its HTTPS port with `tailscale serve --https=8455 off` after confirming ownership. Never reset the Serve configuration.

The opt-in StudioStreamTest uses a real provider and creates a new test conversation. Run only on a dedicated paired emulator with the pi-android workspace selected. It drops its own socket, checks SDK sequence continuity and verifies steering and follow-up exactly once.

```sh
./gradlew :app:assembleDebugAndroidTest -Ppi.targetSdk=28
adb -s "$TEST_SERIAL" install -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb -s "$TEST_SERIAL" shell am instrument -w -e liveStudio yes \
  -e class app.pi.studio.StudioStreamTest pi.mac.test/androidx.test.runner.AndroidJUnitRunner
```

## Studio launcher

The source is `brand/pi-launcher-preview.svg`. Run `python3 tools/studio-launcher.py` to regenerate the Android layers and use `--check` to detect stale resources. The central 72 units of the 108-unit canvas are visible at rest. Android supplies the launcher mask and can tint the monochrome silhouette. The regular launcher uses the original glaze, shadows and cobalt speckle paths. The π outline comes from Adobe Source Serif 4 Semibold Italic (SIL OFL 1.1).

With ANDROID_HOME set, run `python3 tools/check-studio-launcher.py app/build/outputs/apk/release/app-release.apk` to verify the manifest and compiled layer references after resource shrinking.
