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

## Preview any Compose UI locally

After preparation, use the same worker in local scene mode. For example:

```sh
node tools/compose-preview.mjs /Volumes/FastStore/Scratch/pi-scenes \
  '{"scene":"welcome","width":392,"height":870}' \
  '{"scene":"engraving","width":720,"height":150,"dark":false}' \
  '{"scene":"message","state":{"text":"A caption"},"fontScale":1.3}'
```

One JVM draws up to 12 requests in order, writing scene-1.png, scene-2.png, etc.
Use a fresh directory for each comparison. Width and height are dp (392 × 870 by
default). Integer density defaults to 2 pixels per dp (1–4), up to 1440 × 4800 px.
Dark defaults to true. Font scale is 0.5–3, default 1. The frame is taken at
timeMs (0–5000, default 200), and it is one frame: what moves is at its start. With `"calm":true` it is
drawn as with Android's animations off, where everything has arrived. These are Compose configuration overrides, not a
change to the underlying Android hardware or resource set.

To add any screen, component, or combination, add a lambda in
`app/src/preview/kotlin/app/pi/ui/a2ui/ComposeScenes.kt` and prepare again:

```kt
"my-scene" to { state -> MyComposable(label = state.getValue("label").jsonPrimitive.content) },
```

`"theme":"owner"` draws in the owner's theme instead of the default one. The mockup kit (`design/kit`) uses this mode for its pictures and, with the
scene `kit-tokens`, for the theme's values, which are written to scene-N.json.

Use fixture data and no-op callbacks. The host supplies PiTheme and a page background.
Layoutlib does not run a phone's services, gestures, WebView or live camera. Use the
A35 for those. Only compile trusted code. Scene mode is selected at Java startup
with `--scenes`, never by card data. Its stdin takes one JSON object per line;
stdout returns `PI_SCENE:` followed by JSON (width, height, type and base64, or error).
The normal daemon still starts the card-only mode.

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
