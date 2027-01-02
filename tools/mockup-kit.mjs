#!/usr/bin/env node
/**
 * The mockup kit in design/kit: the app's shared parts as HTML, proven against the real components (openspec generated-mockup-kits,
 * in pi-studio-extensions). See design/kit/README.md.
 *
 *   node tools/mockup-kit.mjs check      is the kit still that of the code? Takes a moment.
 *   node tools/mockup-kit.mjs refresh    draws the real components again, takes the theme's values, compares. One to three minutes: run it as a job.
 *   node tools/mockup-kit.mjs draw       the same without preparing the renderer, for when only the kit's own files were changed
 */
import { spawnSync } from "node:child_process";
import { copyFileSync, existsSync, mkdtempSync, readFileSync, rmSync, writeFileSync } from "node:fs";
import { homedir, tmpdir } from "node:os";
import { dirname, join, resolve } from "node:path";
import { fileURLToPath } from "node:url";

const repo = resolve(dirname(fileURLToPath(import.meta.url)), "..");
const kit = join(repo, "design/kit");
const tool = join(process.env.PI_DESIGN_BOARDS ?? join(homedir(), "Code/pi-studio-extensions/packages/pi-design-boards"), "bin/kit.ts");
const fail = (text) => { console.error(text); process.exit(1); };
const run = (program, args, options = {}) => spawnSync(program, args, { cwd: repo, stdio: "inherit", ...options });
const boards = (what) => run(process.execPath, [tool, what, repo]).status === 0;

const what = process.argv[2];
if (!["check", "refresh", "draw"].includes(what)) fail("Usage: node tools/mockup-kit.mjs check|refresh|draw");
if (!existsSync(tool)) fail(`The design board package is not at ${tool}. Set PI_DESIGN_BOARDS to its folder.`);
if (what === "check") process.exit(boards("check") ? 0 : 1);

// What the code is now: pictures of anything else prove nothing. Without a new build they are of the code of the last one.
if (what === "refresh") {
	if (!boards("from")) process.exit(1);
	console.log("preparing the renderer");
	const made = run("bash", ["tools/prepare-card-preview.sh"], { stdio: ["ignore", "pipe", "pipe"], encoding: "utf8", env: { ...process.env, LIMIT_LINES: "60" }, maxBuffer: 1 << 28 });
	if (made.status !== 0) fail(`${made.stdout}\n${made.stderr}`.split("\n").filter((l) => /^e:|FAILED|^< |error:|xception/.test(l)).slice(0, 30).join("\n") || "The renderer could not be prepared.");
}

const { parts, themes = ["light", "dark"] } = JSON.parse(readFileSync(join(kit, "kit.json"), "utf8"));
const look = { theme: "owner", fontScale: 0.875, density: 3 };
const wanted = themes.flatMap((theme) => [
	{ tokens: theme, scene: "kit-tokens", width: 100, height: 20, ...look, dark: theme === "dark" },
	...parts.flatMap((p) => p.samples.map((s) => ({ to: `${p.id}.${s.id}.${theme}.png`, ...s.scene, width: s.width, height: s.height, ...look, dark: theme === "dark" }))),
]);
console.log(`drawing ${wanted.length} pictures of the app's own components`);
const out = mkdtempSync(join(tmpdir(), "mockup-kit-"));
const tokens = {};
try {
	for (let i = 0; i < wanted.length; i += 12) {
		const some = wanted.slice(i, i + 12), dir = join(out, String(i));
		const drawn = run(process.execPath, ["tools/compose-preview.mjs", dir, ...some.map(({ to, tokens, ...request }) => JSON.stringify(request))], { stdio: ["ignore", "ignore", "pipe"], encoding: "utf8", maxBuffer: 1 << 28 });
		if (drawn.status !== 0) fail(drawn.stderr.split("\n").filter((l) => /^Scene|Error|xception/.test(l)).slice(0, 20).join("\n") || drawn.stderr.slice(-2000));
		some.forEach((w, n) => {
			if (w.tokens) Object.assign(tokens, JSON.parse(readFileSync(join(dir, `scene-${n + 1}.json`), "utf8")));
			else copyFileSync(join(dir, `scene-${n + 1}.png`), join(kit, "app", w.to));
		});
	}
} finally { rmSync(out, { recursive: true, force: true }); }
writeFileSync(join(kit, "app/tokens.json"), `${JSON.stringify(tokens, null, 2)}\n`);
console.log("comparing the kit with them");
process.exit(boards("prove") ? 0 : 1);
