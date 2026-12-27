// What is added to the viewer page of the assistant's computer, taken from Rakazo v0.41.0
// (github.com/elie222/rakazo, apps/web/server/novnc-html.ts, Apache License 2.0) and shortened: storage that works without an origin, and the words that tell
// the app how the screen is doing (AgentScreenPage.kt). Nothing the page shows and no key pressed is passed on.
export function shim(html:string,viewOnly:boolean):string{
  const added=`<style>#noVNC_status{display:none!important}</style><script>
(() => {
  const memoryStorage = () => {
    const items = new Map();
    return {
      getItem(key) { return items.has(String(key)) ? items.get(String(key)) : null; },
      setItem(key, value) { items.set(String(key), String(value)); },
      removeItem(key) { items.delete(String(key)); },
      clear() { items.clear(); },
    };
  };
  for (const name of ["localStorage", "sessionStorage"]) {
    Object.defineProperty(window, name, { configurable: true, value: memoryStorage() });
  }
  window.addEventListener("error", (event) => {
    if (/^[a-z-]+-extension:/.test(String(event.filename))) event.stopImmediatePropagation();
  }, true);
  // noVNC probes WebCodecs H.264 support while its modules evaluate. On some Android devices
  // VideoDecoder.flush() never returns, so the page never starts. Screens never use H.264.
  try { delete window.VideoDecoder; } catch {}
  // The app cannot look into this sandboxed frame, so tell it how the screen is doing.
  const report = (rakazoScreen) => {
    // The mobile app's WebView hears only the state word: no URL and none of the page's text.
    try {
      window.ReactNativeWebView?.postMessage(JSON.stringify({ rakazoScreen }));
    } catch {}
  };
  // Only signal activity. Neither keystrokes nor coordinates leave the screen.
  if (!${viewOnly}) {
    let nextPulse = 0;
    const input = () => {
      if (Date.now() < nextPulse) return;
      nextPulse = Date.now() + 5000;
      report("input");
    };
    for (const event of ["keydown", "pointerdown", "wheel"]) window.addEventListener(event, input, true);
  }
  let last = "";
  // Pages that never set noVNC's classes (older Rakazo embed images) still build their viewer
  // canvas, which is as far as they can be followed.
  let classed = false;
  const sync = () => {
    const root = document.documentElement;
    const status = document.getElementById("noVNC_status");
    const failure = root.getAttribute("data-rakazo-screen-error");
    const statusError =
      status && status.classList.contains("noVNC_open") && status.classList.contains("noVNC_status_error");
    const connecting =
      root.classList.contains("noVNC_connecting") || root.classList.contains("noVNC_reconnecting");
    const connected = root.classList.contains("noVNC_connected");
    if (connecting || connected) classed = true;
    const state = connected
      ? "connected"
      : failure !== null || statusError
        ? "failed"
        : connecting
          ? "connecting"
          : classed
            ? last === "connected" || last === "connecting"
              ? "disconnected"
              : ""
            : document.querySelector("#screen canvas")
              ? "connecting"
              : "";
    if (!state || state === last) return;
    last = state;
    report(state);
  };
  const observe = () => {
    sync();
    new MutationObserver(sync).observe(document.documentElement, {
      attributes: true,
      attributeFilter: ["class", "data-rakazo-screen-error"],
      childList: true,
      subtree: true,
    });
  };
  report("loading");
  if (document.readyState === "loading") document.addEventListener("DOMContentLoaded", observe);
  else observe();
})();
</script>`
  // Read out by a screen reader. The page is Rakazo's, his computer is not.
  html=html.replace(/<title>[^<]*<\/title>/i,'<title>His screen</title>')
  return html.includes('<head>')?html.replace('<head>',()=>'<head>'+added):html.replace(/<script\b/i,()=>added+'<script')
}
