#!/usr/bin/env node
/**
 * The goldens: how every screen of the finished app looks, and which code draws it (openspec golden-screens).
 *
 *   node tools/goldens.mjs status              what has a golden, and which screen of the code has none
 *   node tools/goldens.mjs stale [<commit>]    the goldens whose code has changed since they were taken, or since <commit>
 *   node tools/goldens.mjs fresh <screen>      one screen as the code draws it now, for a mock: into build/fresh, the golden stays as it is
 *   node tools/goldens.mjs check <what>        takes them again on the reference phone and compares. What looks the same is current again
 *   node tools/goldens.mjs record <screen>     takes it and keeps it: the new golden, for a changed look that the owner approved
 *   node tools/goldens.mjs board               lays them out as the design board goldens, to look through on the phone (not in git)
 *   node tools/goldens.mjs compare <folder>    compares pictures that were taken before; --built: they are of the code as it is now
 *   node tools/goldens.mjs colours             turns goldens that still hold the phone's Display P3 numbers into sRGB, by calculation
 *
 * <screen>: a name such as feed/stream. <what>: names, or areas such as settings. There is no "all" and no "stale": goldens are looked at when
 * their screen is worked on, not in a batch (openspec mocks-from-today). Each run builds the app first; --no-build uses the last build.
 * The reference phone is a Galaxy A35 (ANDROID_SERIAL, else RFCX40K712T). No other phone draws the same pixels. Its clock and status bar
 * are set for the time of the run and put back.
 */
import { execFileSync, spawn, spawnSync } from "node:child_process";
import { createHash } from "node:crypto";
import { copyFileSync, existsSync, mkdirSync, mkdtempSync, readdirSync, readFileSync, renameSync, rmSync, statSync, writeFileSync } from "node:fs";
import { availableParallelism, tmpdir } from "node:os";
import { dirname, join, relative, resolve } from "node:path";
import { fileURLToPath } from "node:url";
import { convert, pixels, pngToSrgb, ppm } from "./goldens/colours.mjs";

const repo = resolve(dirname(fileURLToPath(import.meta.url)), "..");
const home = process.env.GOLDENS_HOME ?? join(repo, "design/goldens");
const phone = process.env.ANDROID_SERIAL || "RFCX40K712T";
const main = "app/src/main/kotlin";
/** What draws nothing by itself and still decides how everything looks. */
const EVERYWHERE = "app/src/main/kotlin/app/pi/ui/theme/";
const APP = ["app/src/main", "protocol/src/main", "remote-transport/src/main"];
/** 10:00 on the day the first goldens were taken: greetings and dates are the same every time. */
const CLOCK = Date.parse("2026-12-30T10:00:00-07:00");

const git = (...a) => execFileSync("git", ["-C", repo, ...a], { encoding: "utf8", maxBuffer: 1 << 28 }).trim();
const say = (s) => console.log(s);
const fail = (s) => { console.error(s); process.exit(1); };
const files = (dir, ok = () => true) => (existsSync(dir) ? readdirSync(dir, { withFileTypes: true }).flatMap((e) => (e.isDirectory() ? files(join(dir, e.name), ok) : ok(e.name) ? [join(dir, e.name)] : [])) : []);
const hash = (text) => createHash("sha256").update(text).digest("hex").slice(0, 10);
const now = new Map();
const hashOf = (path) => { if (!now.has(path)) now.set(path, existsSync(join(repo, path)) ? hash(readFileSync(join(repo, path))) : null); return now.get(path); };

// ---- The book.
const goldens = () => files(home, (n) => n.endsWith(".json")).filter((f) => !/\/(missing|goldens)\.json$/.test(f)).map((f) => ({ id: relative(home, f).replace(/\.json$/, ""), ...JSON.parse(readFileSync(f, "utf8")) })).sort((a, b) => (a.id < b.id ? -1 : 1));
const code = (g) => Object.entries(g.code).flatMap(([dir, own]) => Object.entries(own).map(([name, h]) => [`${dir}/${name}`, h]));
const stale = (since) => {
	const changed = since ? new Set(git("diff", "--name-only", since, "--", ...APP).split("\n")) : null;
	return goldens().map((g) => ({ id: g.id, by: code(g).filter(([path, h]) => (changed ? changed.has(path) : hashOf(path) !== h)).map(([path]) => path) })).filter((g) => g.by.length);
};
const SCREEN = /^[a-z][a-z0-9-]*\/[a-z0-9][a-z0-9-]*$/;
const chosen = (what) => {
	if (!what.length) fail("Which ones? Names such as feed/stream, or areas such as settings.");
	if (what.some((w) => w === "stale" || w === "all")) fail(`Not in a batch: name the screens you work on, such as feed/stream. "stale" lists what the code may have changed.`);
	return what;
};
const named = (what) => { const all = chosen(what); for (const w of all) if (!SCREEN.test(w)) fail(`${w} is not the name of one screen, such as feed/stream.`); return all; };
/** The golden as it stands in git: one line for each part. */
const write = (at, { id, ...g }) => writeFileSync(`${at}.json`, `${JSON.stringify(g, null, 1).replace(/\[\s+("[^"]*"),\s+([-\d.]+),\s+([-\d.]+),\s+([-\d.]+),\s+([-\d.]+)\s+\]/g, "[$1, $2, $3, $4, $5]")}\n`);

/** The screens and sheets the code has, by the names of their functions. */
function screens() {
	return files(join(repo, main), (n) => n.endsWith(".kt")).flatMap((f) => [...readFileSync(f, "utf8").matchAll(/@Composable\s+(?:@\w+(?:\([^)]*\))?\s+)*(?:(?:internal|private|public)\s+)?fun\s+(?:\w+\.)?([A-Z]\w*(?:Screen|Sheet|Dialog|Pane|Viewer))\s*\(/g)].map((m) => ({ name: m[1], file: relative(join(repo, main), f) })));
}
function status() {
	const all = goldens(), drawn = new Set(all.flatMap((g) => g.draws)), missing = JSON.parse(readFileSync(join(home, "missing.json"), "utf8"));
	const list = screens(), open = list.filter((s) => !drawn.has(s.name) && !missing[s.name]);
	say(`${all.length} goldens, ${files(home, (n) => n.endsWith(".webp")).length} pictures, from ${[...new Set(all.map((g) => g.release))].join(", ")}.`);
	say(`${list.filter((s) => drawn.has(s.name)).length} of ${list.length} screens, sheets and dialogs of the code are in them, ${Object.keys(missing).length} are left out with a reason.`);
	for (const s of open) say(`no golden and no reason: ${s.name} (${s.file})`);
	for (const name of Object.keys(missing)) if (drawn.has(name) || !list.some((s) => s.name === name)) say(`no longer missing: ${name}`);
	const grey = all.filter((g) => g.colours !== "sRGB"); if (grey.length) say(`${grey.length} still hold Display P3 numbers: ${grey.slice(0, 5).map((g) => g.id).join(", ")}. Run: node tools/goldens.mjs colours`);
	return open.length + grey.length;
}

/** Once for each golden, which then says so. Nothing is taken again. */
async function colours() {
	const todo = goldens().filter((g) => g.colours !== "sRGB"); let n = 0;
	const one = async (g) => {
		const at = join(home, g.id), own = files(dirname(at), (x) => x.startsWith(`${g.id.split("/").pop()}.`) && x.endsWith(".webp"));
		// All of them first, so that one that was interrupted is not converted twice.
		for (const f of own) {
			const p = pixels(f); convert(p.rgb);
			await new Promise((done, lost) => { const c = spawn("cwebp", ["-quiet", "-lossless", "-z", "6", "-o", `${f}.part`, "--", "-"], { stdio: ["pipe", "ignore", "inherit"] }); c.on("error", lost); c.on("close", (code) => (code ? lost(new Error(`cwebp: ${f}`)) : done())); c.stdin.end(ppm(p)); });
		}
		for (const f of own) renameSync(`${f}.part`, f);
		write(at, { ...g, colours: "sRGB" }); if (++n % 25 === 0) say(`${n} done`);
	};
	await Promise.all(Array.from({ length: Math.min(8, availableParallelism()) }, async () => { for (let g; (g = todo.shift());) await one(g); }));
	say(n ? `${n} goldens hold sRGB now.` : "All goldens hold sRGB already.");
}

// ---- The phone.
const adb = (...a) => spawnSync("adb", ["-s", phone, ...a], { encoding: "utf8", maxBuffer: 1 << 30 });
const shell = (...a) => adb("shell", ...a).stdout?.trim() ?? "";
function ready(text) {
	if (!shell("getprop", "ro.product.model").includes("A356")) fail(`The reference phone is not there (${phone}). A golden can only be compared on it.`);
	shell("settings", "put", "global", "auto_time", "0"); shell("cmd", "alarm", "set-time", String(CLOCK));
	shell("settings", "put", "global", "sysui_demo_allowed", "1");
	for (const a of [["enter"], ["clock", "-e", "hhmm", "1000"], ["notifications", "-e", "visible", "false"]]) shell("am", "broadcast", "-a", "com.android.systemui.demo", "-e", "command", ...a);
	// The test phone gets real messages. None of them may pop up over a screen that is being taken.
	shell("cmd", "notification", "set_dnd", "none"); shell("settings", "put", "global", "heads_up_notifications_enabled", "0");
	if (shell("settings", "get", "global", "zen_mode") !== "2" || shell("settings", "get", "global", "heads_up_notifications_enabled") !== "0") { back(); fail("Could not keep messages from popping up on the phone, so nothing is taken."); }
	// Samsung's handle at the edge lies over the app.
	shell("settings", "put", "secure", "edge_enable", "0");
	shell("settings", "put", "system", "font_scale", String(text / 100));
	shell("input", "keyevent", "WAKEUP");
}
function back() {
	shell("settings", "put", "system", "font_scale", "1.0");
	shell("cmd", "notification", "set_dnd", "off"); shell("settings", "put", "global", "heads_up_notifications_enabled", "1");
	shell("wm", "size", "reset"); shell("wm", "density", "reset");
	shell("am", "broadcast", "-a", "com.android.systemui.demo", "-e", "command", "exit"); shell("settings", "put", "global", "sysui_demo_allowed", "0");
	shell("settings", "put", "secure", "edge_enable", "1"); shell("settings", "put", "global", "auto_time", "1");
}
/** Play Protect asks for each new build whether Google may have it. The answer is no, and the installation goes on. */
function install(apk, out) {
	const told = join(out, "install.txt"), end = Date.now() + 120_000; writeFileSync(told, "");
	spawn("sh", ["-c", `adb -s '${phone}' install -r -d -g '${apk}' > '${told}' 2>&1; echo over >> '${told}'`], { stdio: "ignore" });
	while (!readFileSync(told, "utf8").includes("over")) {
		if (Date.now() > end) throw new Error(`${apk} was not installed within two minutes. The phone is probably asking something: look at its screen.`);
		execFileSync("sleep", ["2"]);
		if (!shell("dumpsys", "window").includes("PlayProtectDialogsActivity")) continue;
		shell("uiautomator", "dump", "/sdcard/goldens-ask.xml");
		const at = /text="Don.{1,7}t send"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"/.exec(shell("cat", "/sdcard/goldens-ask.xml"));
		if (at) shell("input", "tap", String((+at[1] + +at[3]) / 2 | 0), String((+at[2] + +at[4]) / 2 | 0));
	}
	shell("rm", "-f", "/sdcard/goldens-ask.xml");
	if (!readFileSync(told, "utf8").includes("Success")) throw new Error(`Could not install ${apk}: ${readFileSync(told, "utf8")}`);
}
/** Android lays a notice about 16 KB pages over a debug build until "Don't Show Again" is pressed, and asks again once the app's data is cleared. */
function noNotice() {
	const start = shell("cmd", "package", "resolve-activity", "--brief", "pi.mac").split("\n").pop();
	shell("am", "start", "-n", start);
	for (let i = 0; i < 6; i++) {
		execFileSync("sleep", ["1"]);
		shell("uiautomator", "dump", "/sdcard/goldens-notice.xml");
		const at = /text="Don.{1,7}t Show Again"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"/.exec(shell("cat", "/sdcard/goldens-notice.xml"));
		if (at) { shell("input", "tap", String((+at[1] + +at[3]) / 2 | 0), String((+at[2] + +at[4]) / 2 | 0)); say("dismissed Android's notice about the debug build"); break; }
	}
	shell("rm", "-f", "/sdcard/goldens-notice.xml"); shell("am", "force-stop", "pi.mac");
}
/** Takes [what] and gives the folder of the pictures. A few at a time, so that one that hangs is noticed. */
function take(what, build, text = 100) {
	for (const f of sources()) hashOf(f);
	if (build) {
		// Without them the page of the runtime says that every engine is missing.
		if (!existsSync(join(repo, "app/src/main/jniLibs/arm64-v8a/libtawcroot.so"))) fail("The engines are not in app/src/main/jniLibs. Take them from a checkout that has them, or run tools/fetch-runtime.mjs and tools/build-tawcroot.sh.");
		say("building the app");
		const g = spawnSync("./gradlew", ["-q", ":app:assembleDebug", ":app:assembleDebugAndroidTest"], { cwd: repo, encoding: "utf8", maxBuffer: 1 << 28 });
		if (g.status) fail((g.stderr + g.stdout).split("\n").filter((l) => /^e:|error:|FAILED/.test(l)).slice(0, 20).join("\n") || "The build failed.");
	}
	const out = mkdtempSync(join(tmpdir(), "goldens-")); const lost = [];
	ready(text);
	try {
		for (const apk of ["debug/app-debug.apk", "androidTest/debug/app-debug-androidTest.apk"]) {
			install(join(repo, "app/build/outputs/apk", apk), out);
		}
		noNotice();
		adb("shell", "am", "instrument", "-w", "-e", "class", "app.pi.goldens.GoldenNames", "pi.mac.test/androidx.test.runner.AndroidJUnitRunner");
		const book = adb("shell", "run-as", "pi.mac", "cat", "files/goldens.txt").stdout.trim().split("\n"), wanted = book.filter((id) => what.some((w) => w === "all" || w === id || id.startsWith(`${w}/`)));
		if (!wanted.length) throw new Error(`Nothing in the book is called ${what.join(" or ")}.`);
		// The unfolded ones need another display, so they never share a run.
		const wide = (id) => id.startsWith("unfolded/"), runs = [], order = [...wanted.filter((id) => !wide(id)), ...wanted.filter(wide)]; let n = 0;
		for (const id of order) { const last = runs.at(-1); if (last && last.length < AT_ONCE && wide(last[0]) === wide(id)) last.push(id); else runs.push([id]); }
		for (const ids of runs) {
			const part = ids.join(",");
			for (const [what, to] of [["size", UNFOLDED.size], ["density", UNFOLDED.density]]) shell("wm", what, wide(ids[0]) ? to : "reset");
			shell("cmd", "alarm", "set-time", String(CLOCK)); shell("run-as", "pi.mac", "rm", "-rf", "files/goldens");
			say(`${n + 1} to ${n + ids.length} of ${wanted.length}: ${ids[0]} and on`); n += ids.length;
			spawnSync("adb", ["-s", phone, "shell", "am", "instrument", "-w", "-e", "class", "app.pi.goldens.GoldenScreens", "-e", "goldens", part, "-e", "clock", String(CLOCK), "pi.mac.test/androidx.test.runner.AndroidJUnitRunner"], { encoding: "utf8", maxBuffer: 1 << 28, timeout: 290_000 });
			// Past its limit it would go on on the phone, and nothing after it could start.
			shell("am", "force-stop", "pi.mac");
			const tar = join(out, "part.tar"); writeFileSync(tar, spawnSync("adb", ["-s", phone, "exec-out", "run-as", "pi.mac", "tar", "-cf", "-", "-C", "files", "goldens"], { maxBuffer: 1 << 30 }).stdout);
			if (statSync(tar).size) execFileSync("tar", ["-xf", tar, "-C", out]); rmSync(tar);
			for (const id of ids) {
				const at = join(out, "goldens", id);
				if (existsSync(`${at}.failed`)) lost.push(`${id}: ${readFileSync(`${at}.failed`, "utf8")}`); else if (!existsSync(`${at}.dark.json`)) lost.push(`${id}: the run ended before it`);
				if (lost.at(-1)?.startsWith(`${id}:`)) say(`not taken: ${lost.at(-1)}`);
			}
		}
	} finally { back(); }
	const dir = join(out, "goldens");
	for (const f of files(dir, (n) => n.endsWith(".json"))) {
		const t = JSON.parse(readFileSync(f, "utf8"));
		if (t.space !== "Display P3") throw new Error(`The phone gave ${t.id} in ${t.space}, not in Display P3. Its display mode must be Vivid, as for all goldens.`);
		t.pages.forEach((_, i) => pngToSrgb(`${f.slice(0, -5)}.${i + 1}.png`)); writeFileSync(f, JSON.stringify({ ...t, colours: "sRGB" }));
	}
	return { dir, lost };
}
/** So many in one run: it stays far below the limit, and what goes wrong costs little. */
const AT_ONCE = 8;
/** An unfolded Fold: 870 by 657 dp. The reference phone draws it smaller than it is, and takes the picture at full size. */
const UNFOLDED = { size: "1740x1314", density: "320" };

// ---- From the names Compose gives to the files of this repository.
/** What can draw. Read before a build, so that a golden names the code that was built and not what was written meanwhile. */
const sources = () => [main, "protocol/src/main/kotlin"].flatMap((root) => files(join(repo, root), (n) => n.endsWith(".kt"))).map((f) => relative(repo, f));
let places;
function place(name) {
	if (!places) {
		places = new Map();
		for (const f of sources()) {
			const pack = /^package\s+([\w.]+)/m.exec(readFileSync(join(repo, f), "utf8"))?.[1] ?? "";
			let h = 0; for (const c of pack) h = (Math.imul(h, 31) + c.charCodeAt(0)) | 0;
			places.set(`${f.split("/").pop()}#${Math.abs(h).toString(36)}`, f);
		}
	}
	return places.get(name);
}
/** The files that drew it, with their hashes. Compose's own files have names of the same kind: only what is in this repository counts. */
function pins(g) {
	const own = new Set(files(join(repo, EVERYWHERE), (n) => n.endsWith(".kt")).map((f) => relative(repo, f))), code = {};
	for (const f of new Set([...g.light.files, ...g.dark.files])) { const p = place(f); if (p) own.add(p); }
	for (const p of [...own].sort()) (code[dirname(p)] ??= {})[p.split("/").pop()] = hashOf(p);
	return code;
}
const taken = (dir) => { const all = new Map(); for (const f of files(dir, (n) => n.endsWith(".json"))) { const t = JSON.parse(readFileSync(f, "utf8")); if (t.colours !== "sRGB") fail(`${f} was taken before pictures were kept in sRGB. Take it again.`); const g = all.get(t.id) ?? { id: t.id, title: t.title }; g[t.dark ? "dark" : "light"] = { ...t, base: f.replace(/\.json$/, "") }; all.set(t.id, g); } return [...all.values()].filter((g) => g.light && g.dark); };

function release() {
	const tag = git("tag", "-l", "studio-*", "--merged", "HEAD", "--sort=-v:refname").split("\n")[0];
	const other = git("diff", "--name-only", tag, "--", ...APP);
	if (other && !process.argv.includes("--unreleased")) fail(`The app's code is not that of ${tag}:\n${other}\nA golden shows a release. --unreleased takes it anyway.`);
	return other ? `after ${tag}` : tag;
}
function keep(dir) {
	const from = release(), commit = git("rev-parse", "--short=12", from.startsWith("after ") ? "HEAD" : `${from}^{commit}`); let n = 0;
	for (const g of taken(dir)) {
		const at = join(home, g.id); mkdirSync(dirname(at), { recursive: true });
		for (const f of files(dirname(at), (x) => x.startsWith(`${g.id.split("/").pop()}.`) && x.endsWith(".webp"))) rmSync(f);
		const jobs = ["light", "dark"].flatMap((side) => g[side].pages.map((_, i) => `cwebp -quiet -mt -lossless -z 6 '${g[side].base}.${i + 1}.png' -o '${at}.${side}.${i + 1}.webp'`));
		execFileSync("sh", ["-c", `${jobs.join(" & ")} & wait`]);
		const parts = (s) => s.pages.map((page) => page.filter(([tag]) => !/^(pi-)?root$/.test(tag)));
		write(at, { title: g.title, release: from, commit, phone: g.id.startsWith("unfolded/") ? "Galaxy A35, set to the size of an unfolded Fold" : "Galaxy A35", colours: "sRGB", size: [g.light.width, Math.round(g.light.height ?? 832)], bars: [g.light.top, g.light.bottom], draws: [...new Set([...g.light.draws, ...g.dark.draws])].sort(), code: pins(g), light: parts(g.light), dark: parts(g.dark) }); n++;
	}
	say(`${n} goldens kept, from ${from}.`);
	return n;
}

// ---- Comparing.
const STEP = 26, MOST = 0.0004;
/** A list keeps some rows ready below its edge or behind the tabs, and not always as many. A part counts when its middle is above the system's buttons. */
const onScreen = ([x, y, w, h], { size, bars }) => x + w / 2 > 0 && x + w / 2 < size[0] && y + h / 2 > 0 && y + h / 2 < size[1] - bars[1];
/** Where two pictures differ, without the system's bars. Null when they look the same. */
function differ(a, b, width, top, bottom) {
	const { rgb: x } = pixels(a), { rgb: y } = pixels(b); if (x.length !== y.length) return "another size";
	const rows = x.length / 3 / width; let n = 0, l = width, t = rows, r = 0, d = 0;
	for (let row = top; row < rows - bottom; row++) for (let c = 0; c < width; c++) {
		const i = (row * width + c) * 3;
		if (Math.abs(x[i] - y[i]) > STEP || Math.abs(x[i + 1] - y[i + 1]) > STEP || Math.abs(x[i + 2] - y[i + 2]) > STEP) { n++; if (c < l) l = c; if (c > r) r = c; if (row < t) t = row; if (row > d) d = row; }
	}
	const part = n / (width * (rows - top - bottom));
	return part > MOST ? { part, box: [l, t, r - l + 1, d - t + 1] } : null;
}
/** [built]: the pictures are of the code as it is now, so what looks the same is current (D2). The pictures of a golden stay those that were approved. */
function check(dir, built) {
	let bad = 0, marked = 0; const all = new Map(goldens().map((g) => [g.id, g])), seen = taken(dir);
	for (const g of seen) {
		const was = all.get(g.id); const told = [];
		if (!was) { say(`new     ${g.id}`); continue; }
		if (was.colours !== "sRGB") fail(`${g.id} still holds Display P3 numbers. Run: node tools/goldens.mjs colours`);
		for (const side of ["light", "dark"]) {
			const d = g[side].density, before = files(dirname(join(home, g.id)), (n) => n.startsWith(`${g.id.split("/").pop()}.${side}.`)).length;
			if (before !== g[side].pages.length) told.push(`${side}: ${g[side].pages.length} pages, not ${before}`);
			for (let i = 0; i < Math.min(before, g[side].pages.length); i++) {
				const diff = differ(`${join(home, g.id)}.${side}.${i + 1}.webp`, `${g[side].base}.${i + 1}.png`, Math.round(g[side].width * d), Math.round(g[side].top * d) + 2, Math.round(g[side].bottom * d));
				if (diff) told.push(`${side} ${i + 1}: ${typeof diff === "string" ? diff : `${(diff.part * 100).toFixed(2)}% differs, around ${diff.box.map((v) => Math.round(v / d)).join(", ")} dp`}`);
				// Rows of a list share a name: the first belongs to the first, and so on.
				const by = (parts) => { const all = new Map(); for (const [tag, ...at] of parts) if (!/^(pi-)?root$/.test(tag) && onScreen(at, was)) all.set(tag, [...(all.get(tag) ?? []), at]); return all; };
				const then = by(was[side][i]), here = by(g[side].pages[i]);
				for (const tag of new Set([...then.keys(), ...here.keys()])) {
					const o = then.get(tag) ?? [], p = here.get(tag) ?? [];
					if (o.length !== p.length) told.push(`${side} ${i + 1}: ${tag} is there ${p.length} times, not ${o.length}`);
					else p.forEach((at, n) => { if (at.some((v, k) => Math.abs(v - o[n][k]) > 1)) told.push(`${side} ${i + 1}: ${tag}${p.length > 1 ? ` (${n + 1})` : ""} is at ${at.join(", ")}, not ${o[n].join(", ")}`); });
				}
			}
		}
		if (told.length) { bad++; say(`DIFFERS ${g.id}`); for (const t of told.slice(0, 8)) say(`        ${t}`); if (told.length > 8) say(`        and ${told.length - 8} more`); } else {
			const code = pins(g), old = built && JSON.stringify(code) !== JSON.stringify(was.code);
			if (old) { const { light, dark, code: _, checked: __, ...rest } = was; write(join(home, g.id), { ...rest, checked: git("rev-parse", "--short=12", "HEAD"), code, light, dark }); marked++; }
			say(`same    ${g.id}${old ? ", and current again" : ""}`);
		}
	}
	if (marked) say(`${marked} marked current. Commit design/goldens with your change.`);
	say(`${seen.length - bad} of ${seen.length} look the same. The new pictures are in ${dir}.`);
	return bad;
}

// ---- For a mock (D3).
/** Puts what was taken where a mock is compared with it: each page with the places of its parts, as design_board compare reads them. */
function lay(dir, to) {
	for (const g of taken(dir)) for (const side of ["light", "dark"]) g[side].pages.forEach((page, i) => {
		const at = join(to, `${g.id}.${side}.${i + 1}`), t = g[side]; mkdirSync(dirname(at), { recursive: true });
		const ids = page.map(([tag]) => tag.replace(/[^\w-]+/g, "-"));
		// Rows with one name cannot be told apart by it.
		const parts = page.map(([, x, y, w, h], n) => ({ id: ids[n], x, y, w, h })).filter((p) => !/^(pi-)?root$/.test(p.id) && ids.indexOf(p.id) === ids.lastIndexOf(p.id));
		copyFileSync(`${t.base}.${i + 1}.png`, `${at}.png`); writeFileSync(`${at}.json`, `${JSON.stringify({ width: t.width, height: t.height, top: t.top, bottom: t.bottom, parts }, null, 1)}\n`);
		say(`${relative(repo, at)}.png`);
	});
}

// ---- To look through.
const CHAPTERS = { agents: "Agents and team", artifacts: "Artifacts", research: "Research", feed: "Feed", coding: "Coding", chat: "Chat", files: "Files", settings: "Settings", start: "First start", unfolded: "Unfolded", cards: "Cards" };
function board() {
	const at = join(repo, "design/boards/goldens"), sides = [["light", "Light"], ["dark", "Dark"]], all = goldens(), screens = [];
	rmSync(at, { recursive: true, force: true }); mkdirSync(join(at, "assets"), { recursive: true });
	const plain = (t) => t.replace(/[&<>"]/g, (c) => `&#${c.charCodeAt(0)};`);
	const css = (dark) => `:root{--ground:${dark ? "#001f27" : "#eee8d5"};--text:${dark ? "#eee8d5" : "#073642"};--soft:${dark ? "#93a1a1" : "#4c6168"}}*{box-sizing:border-box;margin:0}body{background:var(--ground);color:var(--text);font:500 15px/20px system-ui,sans-serif}main{padding:28px;display:flex;flex-wrap:wrap;gap:30px 26px}figure{display:flex;flex-direction:column;gap:9px}figure>div{display:flex;gap:9px}figcaption{max-width:0;min-width:100%}small{display:block;color:var(--soft);font-size:13px}img{display:block;width:216px;border-radius:13px}.wide img{width:560px}\n`;
	for (const [side] of sides) { mkdirSync(join(at, side)); writeFileSync(join(at, side, "theme.css"), css(side === "dark")); }
	for (const [area, name] of Object.entries(CHAPTERS)) {
		const own = all.filter((g) => g.id.startsWith(`${area}/`)), each = area === "cards" ? 20 : 18, parts = Math.ceil(own.length / each);
		for (let n = 0; n < parts; n++) {
			const id = parts > 1 ? `${area}-${n + 1}` : area, some = own.slice(n * each, (n + 1) * each);
			screens.push({ id, title: parts > 1 ? `${name}, ${n + 1} of ${parts}` : name, device: { width: 1260, height: 900 }, full: true });
			for (const [side] of sides) writeFileSync(join(at, side, `${id}.html`), `<main>${some.map((g) => `<figure data-id="${g.id.replace("/", "-")}"${area === "unfolded" ? ` class="wide"` : ""}><div>${g[side].map((_, i) => {
				const file = `${g.id.replace("/", "-")}-${side}-${i + 1}.webp`; execFileSync("cwebp", ["-quiet", "-q", "78", "-resize", area === "unfolded" ? "1120" : "432", "0", join(home, `${g.id}.${side}.${i + 1}.webp`), "-o", join(at, "assets", file)]);
				return `<img src="../assets/${file}" alt="${plain(g.title)}, page ${i + 1}">`;
			}).join("")}</div><figcaption>${plain(g.title)}<small>${g.id}</small></figcaption></figure>`).join("\n")}</main>\n`);
		}
	}
	writeFileSync(join(at, "board.json"), `${JSON.stringify({ version: 1, title: "Goldens", brief: `Every screen of the finished app, from ${[...new Set(all.map((g) => g.release))].join(", ")}, as the test phone draws it. Practice data.`, fidelity: "recreation", basis: ["design/goldens/README.md"], directions: sides.map(([id, name]) => ({ id, name, idea: `The app in its ${id} theme.` })), screens }, null, 2)}\n`);
	say(`${screens.length} pages in design/boards/goldens. Render it with design_board.`);
}

const text = Number(/^--text=(\d+(?:\.\d+)?)$/.exec(process.argv.find((a) => a.startsWith("--text")) ?? "--text=87.5")?.[1]);
const [command, ...rest] = process.argv.slice(2).filter((a) => !a.startsWith("--")); const build = !process.argv.includes("--no-build");
const told = (lost) => { if (lost.length) say(`${lost.length} not taken:\n${lost.join("\n")}`); return lost.length; };
if (command === "status") process.exitCode = status() ? 1 : 0;
else if (command === "stale") {
	const list = stale(rest[0]);
	for (const g of list) say(`${g.id}: ${g.by.slice(0, 4).map((p) => p.split("/").pop()).join(", ")}${g.by.length > 4 ? ` and ${g.by.length - 4} more` : ""}`);
	say(list.length ? `${list.length} goldens were drawn by code that has changed. They may still look the same. For one you work on: node tools/goldens.mjs check ${list[0].id}` : "The code of every golden is as it was.");
} else if (command === "fresh") {
	if (named(rest).length !== 1) fail("One screen at a time, such as feed/stream.");
	if (!(text >= 50 && text <= 200)) fail("--text=<percent>, from 50 to 200.");
	const to = join(repo, "build/fresh"); for (const f of files(dirname(join(to, rest[0])), (n) => n.startsWith(`${rest[0].split("/")[1]}.`))) rmSync(f);
	const { dir, lost } = take(rest, build, text); lay(dir, to); process.exitCode = told(lost) ? 1 : 0;
} else if (command === "check") {
	const { dir, lost } = take(chosen(rest), build); const gone = told(lost); process.exitCode = check(dir, build) || gone ? 1 : 0;
} else if (command === "record") {
	const what = named(rest); release();
	const { dir, lost } = take(what, build); const gone = told(lost); keep(dir); process.exitCode = gone ? 1 : 0;
} else if (command === "colours") await colours();
else if (command === "board") board();
else if (command === "compare" && rest[0]) process.exitCode = check(resolve(rest[0]), process.argv.includes("--built")) ? 1 : 0;
else if (command === "keep" && rest[0]) keep(resolve(rest[0]));
else fail("usage: node tools/goldens.mjs status | stale [<commit>] | fresh <screen> [--text=87.5] | check <what> | record <screen> | colours | board");
