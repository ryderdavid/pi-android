#!/usr/bin/env node
/**
 * Copy every artifact pinned in runtime.lock.json into this repository's `runtime-mirror`
 * release, so a build never depends on an upstream still serving an old file.
 *
 * Why: Termux deletes superseded builds. The proot the app ships (`5.1.107.102`) went 404
 * on packages.termux.dev in December 2026 and every APK job in CI failed at the download.
 * `tools/fetch-runtime.mjs` now falls back to this mirror for any pinned artifact; this
 * script is what puts the files there.
 *
 *   node tools/fetch-runtime.mjs --fetch-only   # bytes into build/downloads, digests checked
 *   node tools/mirror-runtime.mjs               # upload the ones the mirror lacks
 *   node tools/mirror-runtime.mjs --check       # report only; exit 1 if any is missing
 *
 * Rules:
 *  - A file is uploaded only if its bytes hash to the digest the lock pins.
 *  - An asset already in the mirror is never replaced. If its digest differs from the lock,
 *    that is reported and the script fails: a pin's bytes do not change, so a mismatch is
 *    either a re-pin that needs a human or tampering.
 *  - Needs `gh` signed in with write access (CI: GH_TOKEN with contents: write).
 */
import { execFileSync } from "node:child_process";
import { createHash } from "node:crypto";
import { existsSync, readFileSync } from "node:fs";
import { dirname, join, resolve } from "node:path";
import { fileURLToPath } from "node:url";

const ROOT = resolve(dirname(fileURLToPath(import.meta.url)), "..");
const CACHE = join(ROOT, "build", "downloads");
const TAG = "runtime-mirror";
const REPO = process.env.PI_RUNTIME_MIRROR_REPO ?? "ryderdavid/pi-android";
const checkOnly = process.argv.includes("--check");

const gh = (args, opts = {}) => execFileSync("gh", args, { encoding: "utf8", ...opts });
const sha256 = (path) => createHash("sha256").update(readFileSync(path)).digest("hex");

const lock = JSON.parse(readFileSync(join(ROOT, "runtime.lock.json"), "utf8")).artifacts;

function release() {
  try {
    return JSON.parse(gh(["api", `repos/${REPO}/releases/tags/${TAG}`], { stdio: ["ignore", "pipe", "pipe"] }));
  } catch {
    return null;
  }
}

let rel = release();
if (rel === null) {
  if (checkOnly) {
    console.error(`release ${TAG} does not exist in ${REPO}`);
    process.exit(1);
  }
  gh(
    [
      "release", "create", TAG, "-R", REPO, "--prerelease", "--latest=false",
      "--title", "Runtime mirror (pinned upstream artifacts)",
      "--notes",
      "Byte-for-byte copies of the files pinned in runtime.lock.json, kept so builds do not " +
        "depend on upstreams that delete old versions. Written by tools/mirror-runtime.mjs; " +
        "tools/fetch-runtime.mjs reads it only after upstream fails, and only accepts bytes " +
        "that match the pinned sha256. Not an app release.",
    ],
    { stdio: "inherit" },
  );
  rel = release();
}

const existing = new Map((rel?.assets ?? []).map((a) => [a.name, a]));
const missing = [];
const problems = [];

for (const [name, { url, sha256: pinned }] of Object.entries(lock)) {
  // GitHub renames `~` to `.` in asset names; fetch-runtime.mjs asks for the same name.
  const file = url.split("/").pop();
  const asset = existing.get(file.replaceAll("~", "."));
  if (asset) {
    const digest = asset.digest?.replace(/^sha256:/, "") ?? null;
    if (digest !== null && digest !== pinned) {
      problems.push(`${name}: mirror has ${file} with sha256 ${digest}, lock pins ${pinned}`);
    } else {
      console.log(`  ${name.padEnd(18)} mirrored`);
    }
    continue;
  }
  missing.push({ name, file, pinned });
}

for (const { name, file, pinned } of missing) {
  if (checkOnly) {
    problems.push(`${name}: ${file} is not in the mirror`);
    continue;
  }
  const path = join(CACHE, file);
  if (!existsSync(path)) {
    problems.push(`${name}: ${file} is not in build/downloads; run fetch-runtime.mjs --fetch-only first`);
    continue;
  }
  const digest = sha256(path);
  if (digest !== pinned) {
    problems.push(`${name}: build/downloads/${file} hashes to ${digest}, lock pins ${pinned}; not uploading`);
    continue;
  }
  gh(["release", "upload", TAG, path, "-R", REPO], { stdio: "inherit" });
  console.log(`  ${name.padEnd(18)} uploaded`);
}

if (problems.length) {
  console.error(`\n${problems.length} problem(s):\n  ${problems.join("\n  ")}`);
  process.exit(1);
}
console.log(`\nmirror complete: ${Object.keys(lock).length} artifacts in ${REPO}@${TAG}`);
