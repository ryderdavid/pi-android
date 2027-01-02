#!/usr/bin/env node
/**
 * What lands on main goes live (openspec live-from-main): the app on the owner's phone, the service on this Mac.
 *
 *   node tools/deploy.mjs watch             what the launch agent com.pi.deploy runs
 *   node tools/deploy.mjs wait [commit]     ends when that landing is live, or says why not. For a background job after landing
 *   node tools/deploy.mjs status            what is live, what is going on, what waits
 *   node tools/deploy.mjs pause | resume    nothing goes out until resume
 *   node tools/deploy.mjs retry             tries again what failed
 *   node tools/deploy.mjs back              the service before this one, at once. The app: git revert, and land
 *   node tools/deploy.mjs install-agent     sets the launch agent up on this Mac
 */
import { execFileSync, spawn } from "node:child_process";
import { appendFileSync, copyFileSync, cpSync, existsSync, mkdirSync, readFileSync, renameSync, writeFileSync } from "node:fs";
import { homedir } from "node:os";
import { basename, dirname, join, resolve } from "node:path";
import { fileURLToPath } from "node:url";

const HERE = resolve(dirname(fileURLToPath(import.meta.url)), "..");
const STATE = process.env.PI_DEPLOY_STATE ?? join(homedir(), ".local/state/pi-deploy");
const NODE = process.env.PI_DAEMON_NODE ?? join(homedir(), "mcp-runtime/node-current/bin/node");
const FOLD = "100.70.101.118:5555", A35 = "RFCX40K712T";
const LOOK_MS = 3_000, FETCH_MS = 60_000, TYPING_MS = 180_000, STARTS_MS = 12_000;
const LABEL = "com.pi.deploy";
const dry = process.argv.includes("--dry-run");

// ------------------------------------------------------------------ what a landing changes

/** In the APK. Tests, previews and words about it are not. */
const APP = [/^app\/(?!src\/(test|androidTest|preview|debug)\/)/, /^(protocol|remote-transport)\/(?!src\/test\/)/, /^gradle\//, /^(gradle\.properties|build\.gradle\.kts|settings\.gradle\.kts|gradlew|runtime\.lock\.json)$/];
/** What scripts/release.sh copies. */
const SERVICE = [/^pi-remote-daemon\/(?!test\/)/, /^app\/src\/main\/assets\/guest\/sdk-host\/host\.bundle\.mjs$/, /^app\/src\/main\/assets\/page\//, /^app\/src\/main\/assets\/pi-extensions\/pi-android-bridge\/(idea|location)\.ts$/, /^docs\/design\/genui-library\/catalog\.json$/];
export const touches = (files) => {
  const code = files.filter((f) => !f.endsWith(".md"));
  return { app: code.some((f) => APP.some((p) => p.test(f))), service: code.some((f) => SERVICE.some((p) => p.test(f))) };
};

/** The newest studio-N tag: what is on the phone. */
export const newest = (tags) => tags.map((t) => /^studio-(\d+)$/.exec(t)).filter(Boolean).map((m) => Number(m[1])).sort((a, b) => b - a)[0] ?? null;

/**
 * What to do now. [files] gives what changed between a commit and main. Live is what the phone and the Mac run; what is built already and
 * waits for the phone, what failed twice and what was taken back count as well, until the app or the service itself changes again. The
 * app goes first, and the service waits for an app that failed with the same landings.
 */
export function plan({ live, state, files }) {
  if (state.paused) return [];
  const changed = (t, since) => !since || touches(files(since))[t];
  const stuck = (t) => (state.failed?.[t]?.tries ?? 0) >= 2 && !changed(t, state.failed[t].commit);
  const due = { app: changed("app", state.waiting?.commit ?? live.app.commit), service: changed("service", state.held?.service ?? live.service.commit) };
  const todo = [];
  if (due.app && !stuck("app")) todo.push("app");
  if (due.service && !stuck("service") && !(due.app && stuck("app"))) todo.push("service");
  return todo;
}

/** How a landing stands, for the chat that waits. Null: not settled yet. */
export function outcome({ contains, touched, live, state }) {
  const lines = [];
  let bad = false;
  for (const t of ["app", "service"]) {
    if (!touched[t]) continue;
    const name = t === "app" ? "The app" : "The service";
    if (live[t].commit && contains(live[t].commit)) { lines.push(`${name}: live as ${live[t].label}.`); continue; }
    if (state.paused) { lines.push(`${name}: not live, because releases are paused since ${state.paused}.`); bad = true; continue; }
    const f = state.failed?.[t];
    if (f && f.tries >= 2 && contains(f.commit)) { lines.push(`${name}: NOT live. ${f.why}`); bad = true; continue; }
    // Only when the phone was looked for and not found: a moment before, it is just about to be installed.
    if (t === "app" && state.waiting?.away && contains(state.waiting.commit)) { lines.push(`${name}: ready as build ${state.waiting.number}, and waits for the phone, which cannot be reached.`); continue; }
    return null;
  }
  return { ok: !bad, text: lines.join("\n") || "It changes neither the app nor the service, so nothing goes out." };
}

// ------------------------------------------------------------------ this Mac

const run = (cmd, args, opts = {}) => execFileSync(cmd, args, { encoding: "utf8", stdio: ["ignore", "pipe", "pipe"], maxBuffer: 64 * 1024 * 1024, ...opts }).trim();
const tried = (work, other = null) => { try { return work(); } catch { return other; } };
const git = (...args) => run("git", ["-C", HERE, ...args]);
const pause = (ms) => new Promise((r) => setTimeout(r, ms));
const say = (text) => { const line = `${new Date().toLocaleString("sv-SE")} ${text}`; console.log(line); tried(() => appendFileSync(join(STATE, "log.txt"), line + "\n")); };

const stateFile = join(STATE, "state.json");
const readState = () => existsSync(stateFile) ? JSON.parse(readFileSync(stateFile, "utf8")) : {};
function keep(change) {
  mkdirSync(STATE, { recursive: true, mode: 0o700 });
  const next = { ...readState(), ...change };
  writeFileSync(stateFile + ".tmp", JSON.stringify(next, null, 1), { mode: 0o600 });
  renameSync(stateFile + ".tmp", stateFile);
  return next;
}
const mainNow = () => git("rev-parse", "refs/remotes/origin/main");
const filesBetween = (from, to) => git("diff", "--name-only", from, to).split("\n").filter(Boolean);
const isIn = (commit, later) => tried(() => { git("merge-base", "--is-ancestor", commit, later); return true; }, false);

async function liveNow() {
  const number = newest(git("tag", "--list", "studio-*").split("\n"));
  const { history } = await import("../pi-remote-daemon/src/release-history.ts"), { agentDirOf, whereabouts } = await import("../pi-remote-daemon/src/build-line.ts");
  const { project } = whereabouts(HERE), last = history(agentDirOf()).findLast((e) => e.project === project && e.target === "daemon" && !e.failed);
  return { app: { commit: number && git("rev-parse", `studio-${number}^{commit}`), number, label: `build ${number}` }, service: { commit: last?.commit ?? null, label: last?.label ?? "unknown" } };
}
const dueNow = (live, main) => ({
  app: !live.app.commit || touches(filesBetween(live.app.commit, main)).app,
  service: !live.service.commit || touches(filesBetween(live.service.commit, main)).service,
});

/** Runs a step with its output in the log, and its own end. */
function step(what, minutes, cmd, args, env = {}) {
  say(what);
  return new Promise((ok, no) => {
    const child = spawn(cmd, args, { cwd: HERE, env: { ...process.env, ...env }, detached: true, stdio: ["ignore", "pipe", "pipe"] });
    let out = "";
    const take = (d) => { out = (out + d).slice(-60_000); tried(() => appendFileSync(join(STATE, "steps.txt"), d)); };
    child.stdout.on("data", take); child.stderr.on("data", take);
    const late = setTimeout(() => { tried(() => process.kill(-child.pid, "SIGKILL")); no(Error(`${what}: not finished after ${minutes} minutes`)); }, minutes * 60_000);
    child.on("error", (e) => { clearTimeout(late); no(e); });
    child.on("close", (code) => { clearTimeout(late); code === 0 ? ok(out) : no(Error(`${what}: exit ${code}\n${out.trim().split("\n").filter((l) => !/^w:|^> Task/.test(l)).slice(-12).join("\n")}`)); });
  });
}

const adb = (device, ...args) => run("adb", ["-s", device, ...args], { timeout: 120_000 });
const there = (device) => { if (device.includes(":")) tried(() => run("adb", ["connect", device], { timeout: 8_000 })); return tried(() => run("adb", ["-s", device, "get-state"], { timeout: 8_000 })) === "device"; };

/** Starts the signed app once on the test phone. Returns why this was left out, or null. */
async function startsOnTheTestPhone(apk) {
  if (!there(A35)) return "the test phone is not connected";
  // Running, or put there a moment ago for a test that is about to begin.
  const busy = () => tried(() => adb(A35, "shell", "pidof", "pi.mac")) || tried(() => {
    const [put, now] = adb(A35, "shell", "dumpsys package pi.mac | grep -m1 lastUpdateTime; date '+%F %T'").split("\n").map((l) => Date.parse(l.replace(/.*=/, "").trim().replace(" ", "T")));
    return now - put < 90_000;
  }, false);
  for (const end = Date.now() + 120_000; busy();) {
    if (Date.now() > end) return "a test is running on the test phone";
    await pause(5_000);
  }
  // A debug build is signed differently.
  tried(() => adb(A35, "uninstall", "pi.mac"));
  adb(A35, "install", "-r", apk);
  try {
    adb(A35, "logcat", "-b", "crash", "-c");
    adb(A35, "shell", "input", "keyevent", "KEYCODE_WAKEUP");
    adb(A35, "shell", "monkey", "-p", "pi.mac", "-c", "android.intent.category.LAUNCHER", "1");
    await pause(STARTS_MS);
    const crash = tried(() => adb(A35, "logcat", "-b", "crash", "-d"), "") ?? "";
    if (!tried(() => adb(A35, "shell", "pidof", "pi.mac")) || /Process: pi\.mac\b/.test(crash)) throw Error("The app ends when it starts, so it was not installed on the Fold.\n" + crash.split("\n").slice(0, 14).join("\n"));
  } finally { tried(() => adb(A35, "uninstall", "pi.mac")); }
  return null;
}

/** Pi is in front of him and the keyboard is up. */
const writing = () => /mInputShown=true/.test(tried(() => adb(FOLD, "shell", "dumpsys input_method | grep -m1 mInputShown"), "") ?? "")
  && /pi\.mac\//.test(tried(() => adb(FOLD, "shell", "dumpsys activity activities | grep -m1 topResumedActivity"), "") ?? "");

async function installWaiting() {
  const { waiting } = readState();
  if (!waiting) return false;
  const away = !there(FOLD);
  if (away !== !!waiting.away) keep({ waiting: { ...waiting, away } });
  if (away) return false;
  if (writing()) say(`Build ${waiting.number} waits until he has finished writing`);
  for (const end = Date.now() + TYPING_MS; writing() && Date.now() < end;) await pause(4_000);
  say(`Installing build ${waiting.number} on the Fold`);
  adb(FOLD, "install", "-r", waiting.apk);
  if (!new RegExp(`versionCode=${waiting.number}\\b`).test(adb(FOLD, "shell", "dumpsys package pi.mac | grep -m1 versionCode"))) throw Error(`The Fold does not say that it has build ${waiting.number}.`);
  run(NODE, ["tools/record-studio-install.mjs"], { cwd: HERE, timeout: 60_000 });
  git("tag", "-f", `studio-${waiting.number}`, waiting.commit);
  keep({ waiting: null });
  tried(() => git("push", "-q", "origin", `studio-${waiting.number}`));
  say(`Build ${waiting.number} is on the Fold (${waiting.commit.slice(0, 8)})`);
  return true;
}

async function app(main, live) {
  const number = Math.max(live.app.number ?? 0, readState().waiting?.number ?? 0) + 1;
  await step(`Building ${number} from ${main.slice(0, 8)}`, 15, "bash", ["tools/build-studio-release.sh"], { PI_VERSION_CODE: String(number) });
  const apk = join(STATE, `studio-${number}.apk`);
  copyFileSync(join(HERE, "app/build/outputs/apk/release/app-release.apk"), apk);
  const left = await startsOnTheTestPhone(apk);
  say(left ? `Not started on the test phone first: ${left}` : `Build ${number} starts on the test phone`);
  // A newer one takes the place of one that still waits for the phone.
  const old = readState().waiting?.apk;
  keep({ waiting: { commit: main, number, apk } });
  if (old && old !== apk) tried(() => run("rm", ["-f", old]));
  if (!await installWaiting()) say(`Build ${number} waits: the Fold cannot be reached`);
}
/** rollout.ts puts the one before it back by itself when the new one does not pass its checks. */
async function service(main) {
  // The script needs the packages of the service; Git does not bring them.
  const lock = readFileSync(join(HERE, "pi-remote-daemon/package-lock.json"), "utf8"), mark = join(HERE, "pi-remote-daemon/node_modules/.deploy-lock");
  if (tried(() => readFileSync(mark, "utf8")) !== lock) {
    await step("Getting the packages of the service", 5, "npm", ["ci", "--omit=dev", "--no-audit", "--no-fund", "--loglevel=error", "--prefix", "pi-remote-daemon"]);
    writeFileSync(mark, lock);
  }
  await step(`Rolling out the service from ${main.slice(0, 8)}`, 8, NODE, ["pi-remote-daemon/scripts/rollout.ts", "deploy", main, "--older", ...(dry ? ["--dry-run"] : [])], { PI_DAEMON_NODE: NODE });
}

/** This checkout becomes [main]. What Git ignores stays: the engine files and what was built. */
function take(main) {
  git("checkout", "-q", "--detach", main);
  if (tried(() => git("diff", "--name-only", "HEAD"), "x")) throw Error(`The checkout ${HERE} has changes of its own.`);
}

async function watch() {
  mkdirSync(STATE, { recursive: true, mode: 0o700 });
  say(`Watching main from ${HERE}`);
  const own = readFileSync(fileURLToPath(import.meta.url), "utf8");
  // One that was ended in the middle of something does not do it any more.
  keep({ doing: null });
  let fetched = 0;
  for (;; await pause(LOOK_MS)) {
    try {
      if (Date.now() - fetched > FETCH_MS) { fetched = Date.now(); tried(() => git("fetch", "-q", "origin", "main")); }
      keep({ beat: Date.now(), pid: process.pid });
      const state = readState();
      if (state.paused) continue;
      if (state.waiting) await installWaiting().catch((e) => say(`Installing did not work: ${e.message}`));
      const main = mainNow(), live = await liveNow();
      for (const t of plan({ live, state: readState(), files: (since) => filesBetween(since, main) })) {
        take(main);
        // A new version of this very script begins again with itself. The launch agent starts it.
        if (readFileSync(fileURLToPath(import.meta.url), "utf8") !== own) { say("This script has changed, beginning again"); process.exit(0); }
        keep({ doing: { what: t, commit: main, since: Date.now() } });
        try {
          await (t === "app" ? app(main, live) : service(main));
          keep({ failed: { ...readState().failed, [t]: undefined }, held: t === "service" ? undefined : readState().held });
        } catch (e) {
          const was = readState().failed?.[t], tries = was?.commit === main ? was.tries + 1 : 1;
          say(`${t} failed, try ${tries}: ${e.message}`);
          keep({ failed: { ...readState().failed, [t]: { commit: main, tries, why: String(e.message).slice(0, 3000), at: Date.now() } } });
          break;
        } finally { keep({ doing: null }); }
      }
    } catch (e) { say(`Something is wrong here: ${e.message}`); await pause(30_000); }
  }
}

async function waitFor(ref = "HEAD") {
  const commit = git("rev-parse", "--verify", ref + "^{commit}");
  tried(() => git("fetch", "-q", "origin", "main"));
  if (!isIn(commit, mainNow())) { console.error(`${commit.slice(0, 8)} is not on main, so it does not go out. Land it first.`); process.exit(2); }
  const before = git("rev-parse", commit + "^"); let told = "";
  for (;; await pause(LOOK_MS)) {
    const state = readState(), live = await liveNow();
    // Everything that is not live up to this landing, because an earlier one may have gone with it.
    const from = (c) => c && isIn(c, commit) ? c : before;
    const touched = { app: touches(filesBetween(from(live.app.commit), commit)).app, service: touches(filesBetween(from(live.service.commit), commit)).service };
    const end = outcome({ contains: (c) => isIn(commit, c), touched, live, state });
    if (end) { console.log(end.text); process.exit(end.ok ? 0 : 1); }
    if (Date.now() - (state.beat ?? 0) > 60_000 && !state.doing) { console.error("The deployer is not running: launchctl kickstart gui/$(id -u)/" + LABEL); process.exit(1); }
    const now = state.doing ? `${state.doing.what === "app" ? "Building and installing the app" : "Rolling out the service"} from ${state.doing.commit.slice(0, 8)}` : "Waiting for its turn";
    if (now !== told) console.log(told = now);
  }
}

async function status() {
  const s = readState(), live = await liveNow(), main = mainNow(), due = dueNow(live, main);
  console.log(`main     ${main.slice(0, 8)}\napp      ${live.app.label} (${live.app.commit?.slice(0, 8)})${due.app ? ", behind main" : ""}\nservice  ${live.service.label} (${live.service.commit?.slice(0, 8)})${due.service ? ", behind main" : ""}`);
  console.log(s.paused ? `paused since ${s.paused}` : Date.now() - (s.beat ?? 0) < 60_000 || s.doing ? "running" : "NOT running");
  if (s.doing) console.log(`now: ${s.doing.what} from ${s.doing.commit.slice(0, 8)}, for ${Math.round((Date.now() - s.doing.since) / 1000)} s`);
  if (s.waiting) console.log(`build ${s.waiting.number} ${s.waiting.away ? "waits: the Fold cannot be reached" : "is about to be installed"}`);
  if (s.held?.service) console.log("the service was taken back and is held until it changes again");
  for (const [t, f] of Object.entries(s.failed ?? {})) if (f) console.log(`${t} failed ${f.tries}x at ${f.commit.slice(0, 8)}: ${f.why}`);
}

async function back() {
  const { history } = await import("../pi-remote-daemon/src/release-history.ts"), { agentDirOf, whereabouts } = await import("../pi-remote-daemon/src/build-line.ts");
  const { project } = whereabouts(HERE), all = history(agentDirOf()).filter((e) => e.project === project && e.target === "daemon" && !e.failed);
  const now = all.at(-1), before = all.findLast((e) => e.commit !== now.commit);
  // First, so that the watcher does not roll the newer one out again.
  keep({ held: { service: mainNow() } });
  console.log(`From ${now.label} back to what ${before.label} ran (${before.commit.slice(0, 8)}). Revert the change on main as well.`);
  execFileSync(NODE, [join(HERE, "pi-remote-daemon/scripts/rollout.ts"), "deploy", before.commit, "--older"], { stdio: "inherit", env: { ...process.env, PI_DAEMON_NODE: NODE } });
}

/** A checkout of its own, so that no session's work is ever in a release. */
function installAgent() {
  const top = dirname(git("rev-parse", "--path-format=absolute", "--git-common-dir")), place = join(top, ".worktrees/deploy");
  if (!existsSync(place)) git("worktree", "add", "-q", "--detach", place, "refs/remotes/origin/main");
  for (const f of ["local.properties"]) copyFileSync(join(top, f), join(place, f));
  // Git ignores the phone's own engine, and this Mac cannot make it (docs/pi-studio.md).
  const from = join(process.argv[3] ?? HERE, "app/src/main"), to = join(place, "app/src/main");
  for (const f of ["assets/runtime-revision.txt", "assets/runtime", "assets/runtime-payloads", "jniLibs"]) { if (!existsSync(join(from, f))) throw Error(`${join(from, f)} is missing. Name a checkout that has made a release.`); cpSync(join(from, f), join(to, f), { recursive: true }); }
  mkdirSync(STATE, { recursive: true, mode: 0o700 });
  // Not through Studio Launcher: that gives Full Disk Access, which a script that changes with every landing must not have.
  const args = [NODE, join(place, "tools/deploy.mjs"), "watch"];
  const sdk = join(homedir(), "Library/Android/sdk"), env = { HOME: homedir(), ANDROID_HOME: sdk, JAVA_HOME: "/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home", PI_DAEMON_NODE: NODE, PATH: [dirname(NODE), dirname(run("which", ["adb"])), "/opt/homebrew/bin", "/usr/local/bin", "/usr/bin", "/bin", "/usr/sbin", "/sbin"].join(":") };
  const text = (t) => `<string>${t.replace(/&/g, "&amp;").replace(/</g, "&lt;")}</string>`;
  const plist = `<?xml version="1.0" encoding="UTF-8"?>\n<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">\n<plist version="1.0"><dict>\n<key>Label</key>${text(LABEL)}\n<key>ProgramArguments</key><array>${args.map(text).join("")}</array>\n<key>WorkingDirectory</key>${text(place)}\n<key>EnvironmentVariables</key><dict>${Object.entries(env).map(([k, v]) => `<key>${k}</key>${text(v)}`).join("")}</dict>\n<key>RunAtLoad</key><true/><key>KeepAlive</key><true/><key>ThrottleInterval</key><integer>10</integer>\n<key>StandardOutPath</key>${text(join(STATE, "job.out.log"))}\n<key>StandardErrorPath</key>${text(join(STATE, "job.err.log"))}\n</dict></plist>\n`;
  const file = join(homedir(), "Library/LaunchAgents", LABEL + ".plist"), me = `gui/${process.getuid()}`;
  writeFileSync(file, plist, { mode: 0o600 });
  tried(() => run("launchctl", ["bootout", `${me}/${LABEL}`]));
  run("launchctl", ["bootstrap", me, file]);
  console.log(`${LABEL} runs from ${place}. To take it away: launchctl bootout ${me}/${LABEL}, and delete ${file}`);
}

if (process.argv[1] && resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
  const [, , command, arg] = process.argv;
  switch (command) {
    case "watch": await watch(); break;
    case "wait": await waitFor(arg); break;
    case "status": await status(); break;
    case "pause": keep({ paused: new Date().toLocaleString("sv-SE") }); console.log("Paused. What lands waits."); break;
    case "resume": keep({ paused: null }); console.log("Goes on."); break;
    case "retry": keep({ failed: {} }); console.log("It is tried again."); break;
    case "back": await back(); break;
    case "install-agent": installAgent(); break;
    // Everything a rollout of the service does, without doing it.
    case "try-service": mkdirSync(STATE, { recursive: true, mode: 0o700 }); if (!dry) throw Error("Only with --dry-run."); await service(mainNow()); break;
    default: console.error("Use watch, wait [commit], status, pause, resume, retry, back or install-agent."); process.exit(2);
  }
}
