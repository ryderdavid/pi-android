# Pi Android Remote Fork

Updated 2026-12-16 15:04 MST (America/Phoenix)

## Track 1 — Studio transport

Beads personal-swba tracks all three phases. Baseline personal-swba.1 passed. Transport personal-swba.2 is active. [OpenSpec change](openspec/changes/add-remote-mac-studio-transport/) passed strict validation. The owner provided a new launcher SVG after the initial delivery. Signed launcher update personal-swba.5 was installed in place. Cold offline verification remains open. Ryder requested install-only on the Fold8. Leave the phone UI under his control. See [setup and operations](docs/pi-studio.md). Knowledge and Projects (personal-swba.3), native canvases and signed delivery (personal-swba.4) follow these gates.

## Evidence

- [Pinned source](https://github.com/ryderdavid/pi-android/commit/060aa9549de780c31d07aa7d6e7c0fc37eaa57ac) v0.4.3. Pristine target-28 assembly succeeded in 8m09s. Use a 6 GiB Gradle JVM and in-process Kotlin on the Studio. The stock 768 MiB compiler heap filled up. Ryder chose sideload28 throughout.
- The source archive excludes runtime assets. Staged the matching sideload28 release’s OS payloads and native launchers after SHA-256 verification. Runtime revision d23eb34987b914aa. Isolated package pi.mac protects the pre-existing app.pi install. The Termux prefix requires an equal-width package name.
- Pi SDK 1.10.0 comes from tools/pi-engine.lock.json. SDK host contract and 408 behavior checks passed after adjusting Darwin shortcut ordering. JVM protocol (270), transport (2) and Android app (254) checks passed in earlier integration builds. Node daemon type check and loopback tests passed including authentication, real SDK, file confinement, PTY and bounded replay.
- LaunchAgent com.pi.remote-daemon serves loopback 4173 via tailnet-only HTTPS 8455, preserving 18 existing listeners. Fold8 verified HTTPS with 401 before pairing and 200 with ephemeral authenticated probe. The original personal app.pi is unchanged.
- StudioLab emulator authenticated through Keystore-backed pairing. Chat shell uname returned Linux on Ubuntu and Darwin on Mac. The remote terminal returned Darwin, the selected checkout path and 45 rows by 129 columns. The same terminal resized to 53 rows by 67 columns when folded.
- Android instrumentation StudioStreamTest passed against the real provider in 5.457 seconds. It dropped the live WSS connection after streaming started, recovered contiguous SDK event sequences and verified exactly three user messages including one steer and one follow-up and the required final reply. Cold restart separately retained the same session identifier digest and visible conversation.
- The remote file tree opened remote-transport/build.gradle.kts in two panes. The session picker listed two conversations and switched between them. A real SDK edit replaced BLUE with GREEN in an ignored test file. The expanded Changed This Session sheet highlighted the exact words and +1/−1. The Kotlin transport test recovered after exhausting a 16-frame buffer. The SDK extension test rendered an interactive virtual terminal widget over the daemon, accepted input and emitted a new revision. The project’s i18n, startup, Android API and nested-comment checks passed.
- Explicit fallback returned Linux, with no Studio transcript on the local screen. The native Termux bootstrap shipped OpenSSL 3 while Node required OpenSSL 4. Repaired the failed emulator install through the normal setup path by selecting current OpenSSL plus its compatibility package. Both libcrypto ABIs are present. In-app which node returned /data/data/pi.mac/files/tmx/usr/bin/node, version 24.24.0. Verified the runtime staging script against all 40 source files.
- Private evidence directory ~/Documents/Codex/2026-12-16-https-drive-google-com-drive-folders contains sources/01.txt through 03.txt, baseline-pristine.log, sdk-tests.log, test2.log, remote-test.log, studio-build.log, pty-build2.log, ubuntu.png, studio.png, pty-verified.png, pty-cover-result.png, stream-result.log, restored.png, file-read.png, fallback.png, termux.png, tui2.log, phase1-regression.log openssl.log, sessions.png, changes.log, live-diff.png and eviction.log.

## Current signed Track 1 build

- Version 0.4.3-studio.1 (23), pi.mac sideload28. [Verified build 23](build/verified/Pi-Studio-sideload28-23.apk) SHA-256 1fbe40bc915d4f2af6db1c33a49800cb6200bc96626b850920eaebc39a136349. Signed with the existing Studio identity. Installed over 22 on Fold8 at 15:03:59 MST, firstInstallTime unchanged. The APK hash matched and app.pi remained in place. No phone UI interaction.
- The owner-supplied [SVG](brand/pi-launcher-preview.svg) now supplies the adaptive launcher icon. Android applies its own mask. The boot and empty-chat image is a separate in-app resource that still shows the upstream emblem in 23.
- Verified source and compiled manifest, 50 background paths, 5 relief layers and monochrome outline. After Android system service timeouts and a reboot on ReleaseLab, the signed upgrade passed and Android displayed the cobalt π. Ubuntu returned Linux and the process survived both postures. Evidence in release-icon.log, new-launcher.png, icon-open-linux.png and icon-cover-check.png.
- Git status regression 2d0d7faa and daemon type checks passed, including a real repository and paths with spaces and line breaks.

## Initial signed Track 1 build

- Package pi.mac, version 0.4.3 (22), target 28. Installed 2026-12-16 14:31:25 MST alongside the existing app.pi on the physical Fold8. Verified matching on-device SHA-256 and notLaunched=true. No phone UI interaction or pairing was performed.
- APK SHA-256 4891e7c0d849aaf9e473e0ca02588db824a7ad3abd3a21e7dfed2bb0094d13c4. [Local build 22](build/verified/pi-studio-22.apk). Keep the private identity out of the repo.
- ReleaseLab Android 16 startup showed system service timeouts originating before installation. After an AVD reboot the signed APK provisioned Ubuntu, preserved the draft across folding, returned Linux on the cover display and retained output after unfolding. Both displays used the same Pi process. Tailscale and Termux tests above ran on the dedicated debug emulator.
- In the private evidence directory see Pi-Studio-transport-evidence.html, release1.log, signed-cover-command.png and signed-open-command.png. Hardware posture testing belongs to the owner.

## Constraints

The project uses the personal Beads board. The unrelated home-directory board's Git setting does not govern this fork. Attached the exact matching Git history without replacing the source. Branch `feature/pi-studio` starts at `060aa954`. Local milestone `4d447271` records the transport and first signed build. The live authenticated Tailscale changes endpoint returned HTTP 200, branch `feature/pi-studio` and a diff containing the release version change. See `git-changes.log` alongside the evidence. A dedicated, owner-only signing identity has been created outside the source tree. The first private release passed lint, v2 signature, package, target and payload checks. Build with bash tools/build-studio-release.sh or check an existing artifact with --verify. The public upstream development key cannot protect a privileged paired client.
