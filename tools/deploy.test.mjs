import assert from "node:assert/strict";
import { test } from "node:test";
import { newest, outcome, plan, touches } from "./deploy.mjs";

test("a landing changes the app, the service, both or nothing", () => {
  const both = (app, service) => ({ app, service });
  assert.deepEqual(touches(["app/src/main/kotlin/app/pi/A.kt"]), both(true, false));
  assert.deepEqual(touches(["protocol/src/main/kotlin/M.kt", "gradle/libs.versions.toml"]), both(true, false));
  assert.deepEqual(touches(["pi-remote-daemon/src/server.ts"]), both(false, true));
  assert.deepEqual(touches(["app/src/main/assets/guest/sdk-host/host.bundle.mjs"]), both(true, true));
  assert.deepEqual(touches(["app/src/main/assets/page/chart.js"]), both(true, true));
  assert.deepEqual(touches(["app/src/androidTest/kotlin/T.kt", "app/src/test/kotlin/T.kt", "pi-remote-daemon/test/a.test.ts", "protocol/src/test/kotlin/T.kt", "docs/pi-studio.md", "design/boards/x/a.html", "openspec/specs/feed/spec.md", ".beads/interactions.jsonl", "tools/deploy.mjs", "pi-remote-daemon/README.md", "AGENTS.md"]), both(false, false));
});
test("the number on the phone is the highest, not the last by name", () => {
  assert.equal(newest(["studio-99", "studio-178", "studio-20", "studio-x", "other"]), 178);
  assert.equal(newest([""]), null);
});
test("app first, one that failed twice waits for something new, and holds a service of the same landings", () => {
  const app = "app/src/main/A.kt", service = "pi-remote-daemon/src/a.ts", live = { app: { commit: "l" }, service: { commit: "l" } };
  const ask = (state, since) => plan({ live, state, files: (c) => since[c] ?? assert.fail("asked for " + c) });
  assert.deepEqual(ask({}, { l: [app, service] }), ["app", "service"]);
  assert.deepEqual(ask({ paused: "now" }, {}), []);
  assert.deepEqual(ask({}, { l: ["docs/a.md"] }), []);
  const failed = (t, tries) => ({ failed: { [t]: { commit: "f", tries } } });
  assert.deepEqual(ask(failed("app", 1), { l: [app, service] }), ["app", "service"], "once more");
  assert.deepEqual(ask(failed("app", 2), { l: [app, service], f: ["docs/a.md"] }), [], "a note mends nothing");
  assert.deepEqual(ask(failed("app", 2), { l: [app, service], f: [app] }), ["app", "service"], "something new");
  assert.deepEqual(ask({ held: { service: "h" } }, { l: [service], h: ["docs/a.md"] }), [], "taken back");
  assert.deepEqual(ask({ held: { service: "h" } }, { l: [service], h: [service] }), ["service"]);
  assert.deepEqual(ask({ waiting: { commit: "w" } }, { l: [app, service], w: ["docs/a.md"] }), ["service"], "built already, waits for the phone");
  assert.deepEqual(ask({ waiting: { commit: "w" } }, { l: [app], w: [app] }), ["app"], "a newer one takes its place");
});
test("the chat that landed it hears how it ended", () => {
  const live = { app: { commit: "a", label: "build 5" }, service: { commit: "s", label: "roll9" } }, touched = { app: true, service: false };
  const ask = (more) => outcome({ contains: () => false, touched, live, state: {}, ...more });
  assert.equal(ask(), null, "still going on");
  assert.deepEqual(ask({ contains: (c) => c === "a" }), { ok: true, text: "The app: live as build 5." });
  assert.equal(ask({ state: { failed: { app: { commit: "m", tries: 1, why: "x" } } } }), null, "is tried again");
  assert.equal(ask({ contains: (c) => c === "m", state: { failed: { app: { commit: "m", tries: 2, why: "It broke." } } } }).ok, false);
  assert.match(ask({ contains: (c) => c === "w", state: { waiting: { commit: "w", number: 6, away: true } } }).text, /build 6, and waits for the phone/);
  assert.equal(ask({ contains: (c) => c === "w", state: { waiting: { commit: "w", number: 6 } } }), null, "about to be installed");
  assert.equal(ask({ state: { paused: "noon" } }).ok, false);
  assert.match(ask({ touched: { app: false, service: false } }).text, /nothing goes out/);
});
