#!/usr/bin/env node
// Local trusted preview runtime only. One JVM for all the requested pictures.
import { spawnSync } from "node:child_process";
import { existsSync, mkdirSync, writeFileSync } from "node:fs";
import { join, resolve } from "node:path";
import { fileURLToPath } from "node:url";

const [out, ...requests] = process.argv.slice(2);
if (!out || !requests.length || requests.length > 12) {
    console.error('Usage: node tools/compose-preview.mjs OUTPUT_DIR \'{"scene":"welcome"}\' [JSON ...] (up to 12)');
    process.exit(2);
}
const frames = requests.map(request => {
    const data = JSON.parse(request);
    if (typeof data?.scene !== "string") throw Error("A scene name is required");
    return JSON.stringify(data);
});
const args = fileURLToPath(new URL("../app/build/card-preview/java.args", import.meta.url));
if (!existsSync(args)) throw Error("Run bash tools/prepare-card-preview.sh in this checkout first");
const java = process.env.PI_CARD_JAVA_HOME ?? "/Applications/Android Studio.app/Contents/jbr/Contents/Home";
const { HOME, TMPDIR, PATH } = process.env;
const result = spawnSync(join(java, "bin/java"), ["-Xmx768m", "-Djava.awt.headless=true", "@" + args, "--scenes"], {
    env: { HOME, TMPDIR, PATH, LANG: "en_US.UTF-8" },
    input: frames.join("\n") + "\n", encoding: "utf8", timeout: 90000,
    maxBuffer: 96 * 1024 * 1024, stdio: ["pipe", "pipe", "inherit"],
});
if (result.error) throw result.error;
if (result.status !== 0) throw Error("Compose preview worker failed");
const replies = result.stdout.split("\n").filter(line => line.startsWith("PI_SCENE:"));
if (replies.length !== frames.length) throw Error("Missing Compose preview reply; prepare the checkout again");
mkdirSync(out, { recursive: true });
replies.forEach((line, i) => {
    const reply = JSON.parse(line.slice("PI_SCENE:".length));
    if (reply.error || reply.type !== "image/png") {
        console.error(`Scene ${i + 1}: ${reply.error || "Invalid image"}`);
        process.exitCode = 1;
        return;
    }
    const path = resolve(out, `scene-${i + 1}.png`);
    writeFileSync(path, Buffer.from(reply.base64, "base64"));
    if (reply.tokens) writeFileSync(resolve(out, `scene-${i + 1}.json`), JSON.stringify(reply.tokens, null, 2) + "\n");
    console.log(`${path} (${reply.width} × ${reply.height})`);
});
