# Drawing Pi elements without an Android VM

The assistant's element preview is optional. The phone always renders messages itself.
Layoutlib 17.0.3 ships an x86-64 Linux JNI binary and an Apple Silicon macOS binary;
use the latter, not translation in Colima. Paparazzi 2.0.0-alpha06 is only applied
when building with `-PcardPreview`. It does not ship in the app.

## Prepare

From a stable, trusted checkout of main on the Mac with the Android SDK configured
and ARM64 JDK 17, run `bash tools/prepare-card-preview.sh`. It checks a real card
in all four looks and prints the absolute path to a Java argument file. Keep this
checkout, the outputs and its Gradle cache available. The argument file references
them; it is not a portable distribution. Prepare again after app or dependency
changes, a clean or cache eviction. Do not point the daemon at a writable client
upload, untrusted branch or short-lived development checkout.

## Enable on the next authorized daemon rollout

Set `PI_CARD_PREVIEW_ARGS` in the daemon environment to the printed absolute path.
Leave it unset to revert to the existing drawer/phone behavior. The daemon launches
Java directly (Java 21 from Android Studio, or PI_CARD_JAVA_HOME pointing at a compatible JDK), with a 768 MiB maximum heap
(not a total RSS limit). It does not start Gradle, a VM host, an HTTP endpoint or
a login item. The first request creates a worker. One worker processes requests
serially; after five minutes idle, at daemon shutdown, on active cancellation or a
broken response it is discarded. Worker failure leaves the existing WebSocket
drawer/phone fallback in place. A refused card stays refused.

## Verify, without a phone

From `pi-remote-daemon`, with Node 24, PI_CARD_PREVIEW_ARGS set as above and
PI_ELEMENTS set to the local pi-elements package directory, run
`node --test test/e2e/card-drawer.e2e.ts`. Set PI_DRAWER_OUT to a scratch
directory to inspect the JPEGs. Layoutlib is a preview, not proof of exact device
rasterization. The emulator service is not needed and should remain disabled.
