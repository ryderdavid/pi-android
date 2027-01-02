import assert from "node:assert/strict";
import { execFileSync, spawnSync } from "node:child_process";
import { existsSync, mkdirSync, mkdtempSync, readFileSync, rmSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { join, resolve } from "node:path";
import { after, test } from "node:test";
import { convert, pixels, pngToSrgb, ppm, toSrgb } from "./goldens/colours.mjs";

const tool = resolve(import.meta.dirname, "goldens.mjs"), root = mkdtempSync(join(tmpdir(), "goldens-test-"));
after(() => rmSync(root, { recursive: true, force: true }));
const off = (a, b) => Math.max(...[16, 8, 0].map((s) => Math.abs((a >> s & 255) - (b >> s & 255))));
const run = (home, ...args) => spawnSync(process.execPath, [tool, ...args], { encoding: "utf8", env: { ...process.env, GOLDENS_HOME: home, ANDROID_SERIAL: "no-phone" } });

test("the phone's numbers become those of the theme", () => {
	// What the A35 gave for the page, the text and the bar in light, and the page in dark.
	for (const [p3, srgb] of [[0xfcf6e5, 0xfdf6e3], [0x223137, 0x1e3238], [0xf2ecda, 0xf3ecd8], [0x0e2a35, 0x002b36]]) assert.ok(off(toSrgb(p3), srgb) <= 1, `${p3.toString(16)} became ${toSrgb(p3).toString(16)}`);
	for (const same of [0x000000, 0x808080, 0xffffff]) assert.equal(toSrgb(same), same);
	assert.equal(toSrgb(0x00ff00), 0x00ff00, "what sRGB cannot show stays at its edge");
});

/** A golden [home] and what the phone took [now], as goldens.mjs writes them, 40 × 40 pixels at one pixel per dp. */
function pair(name, { colours = "sRGB", color = 0xfdf6e3, at = 10 } = {}) {
	const home = join(root, name, "home"), dir = join(root, name, "now"), code = { "app/src/main/kotlin/app/pi/ui/theme": { "PiTheme.kt": "old" } };
	for (const d of [home, dir]) mkdirSync(join(d, "feed"), { recursive: true });
	const picture = (c) => ppm({ width: 40, height: 40, rgb: Buffer.from(Array.from({ length: 1600 }, () => [c >> 16, c >> 8 & 255, c & 255]).flat()) });
	for (const side of ["light", "dark"]) {
		execFileSync("cwebp", ["-quiet", "-lossless", "-o", join(home, `feed/stream.${side}.1.webp`), "--", "-"], { input: picture(0xfdf6e3) });
		writeFileSync(join(dir, `feed/stream.${side}.1.png`), picture(color));
		writeFileSync(join(dir, `feed/stream.${side}.json`), JSON.stringify({ id: "feed/stream", title: "Feed", dark: side === "dark", colours: "sRGB", density: 1, top: 0, bottom: 0, width: 40, height: 40, draws: [], files: [], pages: [[["feed", at, 10, 20, 20]]] }));
	}
	const json = join(home, "feed/stream.json");
	writeFileSync(json, `${JSON.stringify({ title: "Feed", release: "studio-1", ...(colours && { colours }), size: [40, 40], bars: [0, 0], draws: [], code, light: [[["feed", 10, 10, 20, 20]]], dark: [[["feed", 10, 10, 20, 20]]] }, null, 1)}\n`);
	return { home, dir, read: () => JSON.parse(readFileSync(json, "utf8")), picture: () => readFileSync(join(home, "feed/stream.light.1.webp")) };
}

test("the same look is current again, and its pictures stay", () => {
	const g = pair("same"), before = g.picture();
	assert.match(run(g.home, "stale").stdout, /feed\/stream/);
	const r = run(g.home, "compare", g.dir, "--built");
	assert.equal(r.status, 0, r.stderr); assert.match(r.stdout, /same +feed\/stream, and current again/);
	assert.doesNotMatch(run(g.home, "stale").stdout, /feed\/stream/);
	assert.deepEqual(g.picture(), before); assert.equal(g.read().release, "studio-1"); assert.ok(g.read().checked);
});

test("nothing is marked when it looks different, or when nobody knows the code of the pictures", () => {
	for (const [name, change, flags] of [["colour", { color: 0xb0a080 }, ["--built"]], ["place", { at: 14 }, ["--built"]], ["unknown", {}, []]]) {
		const g = pair(name, change), before = g.read(); const r = run(g.home, "compare", g.dir, ...flags);
		assert.equal(r.status, name === "unknown" ? 0 : 1, name); assert.deepEqual(g.read(), before, name);
	}
});

test("old numbers are converted once, and not compared before", () => {
	const g = pair("grey", { colours: null });
	assert.notEqual(run(g.home, "compare", g.dir, "--built").status, 0);
	assert.equal(run(g.home, "colours").status, 0); const once = g.picture();
	assert.equal(pixels(join(g.home, "feed/stream.light.1.webp")).rgb.readUIntBE(0, 3), toSrgb(0xfdf6e3)); assert.equal(g.read().colours, "sRGB");
	assert.match(run(g.home, "colours").stdout, /already/); assert.deepEqual(g.picture(), once);
});

test("a png from the phone is written again in sRGB", () => {
	const file = join(root, "shot.png"), rgb = Buffer.from([0xfc, 0xf6, 0xe5, 0x0e, 0x2a, 0x35]);
	execFileSync("ffmpeg", ["-v", "error", "-f", "image2pipe", "-c:v", "ppm", "-i", "-", file], { input: ppm({ width: 2, height: 1, rgb }) });
	pngToSrgb(file); assert.deepEqual(pixels(file), { width: 2, height: 1, rgb: convert(rgb) }); assert.ok(existsSync(file));
});

test("no batches", () => {
	const { home } = pair("batch");
	for (const args of [["check", "stale"], ["check", "all"], ["record", "stale"], ["record", "all"], ["record", "feed"], ["fresh", "feed"], ["fresh", "stale"], ["fresh"], ["fresh", "feed/stream", "feed/empty"], ["fresh", "feed/stream", "--text=0"]]) {
		const r = run(home, ...args); assert.equal(r.status, 1, args.join(" ")); assert.doesNotMatch(r.stdout, /building/, args.join(" "));
	}
});
