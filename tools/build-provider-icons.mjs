#!/usr/bin/env node
/**
 * Writes the provider icons (openspec short-model-names) as drawables from @lobehub/icons-static-svg (MIT, see NOTICE).
 *
 *   npm pack @lobehub/icons-static-svg@1.107.0 && tar xzf lobehub-icons-static-svg-1.107.0.tgz
 *   node tools/build-provider-icons.mjs package/icons
 */
import { readFileSync, writeFileSync } from "node:fs";
import { join, resolve } from "node:path";
import { fileURLToPath } from "node:url";

const ICONS = ["anthropic", "antgroup", "azure", "baseten", "bedrock", "bytedance", "cerebras", "cloudflare", "cohere", "deepseek", "fireworks",
  "gemini", "githubcopilot", "groq", "huggingface", "ibm", "kimi", "liquid", "lmstudio", "meta", "microsoft", "minimax", "mistral", "moonshot",
  "nousresearch", "nova", "nvidia", "ollama", "omlx", "openai", "opencode", "openrouter", "perplexity", "poolside", "qwen", "reka", "stepfun",
  "tencent", "together", "typesafeai", "upstage", "vercel", "vertexai", "xai", "xiaomimimo", "zai"];
const from = process.argv[2];
if (!from) throw new Error("give the folder with the SVG files");
const to = join(resolve(fileURLToPath(import.meta.url), "../.."), "app/src/main/res/drawable");

/** Arc flags may be written without spaces ("0 100 2.5"), which Android's path parser does not accept in every version. */
function plain(d) {
  const size = { m: 2, l: 2, h: 1, v: 1, c: 6, s: 4, q: 4, t: 2, a: 7, z: 0 };
  return d.replace(/([a-z])([^a-z]*)/gi, (_, cmd, rest) => {
    const n = size[cmd.toLowerCase()], out = [];
    let left = rest;
    while ((left = left.replace(/^[\s,]+/, ""))) {
      const at = out.length % (n || 1), flag = cmd.toLowerCase() === "a" && (at === 3 || at === 4);
      const m = (flag ? /^[01]/ : /^[-+]?(?:\d+\.?\d*|\.\d+)(?:e[-+]?\d+)?/i).exec(left);
      if (!m) throw new Error(`cannot read "${left}" in ${cmd}`);
      out.push(m[0]);
      left = left.slice(m[0].length);
    }
    if (n ? !out.length || out.length % n : out.length) throw new Error(`${cmd} has ${out.length} numbers`);
    return cmd + out.join(" ");
  });
}

for (const name of ICONS) {
  const svg = readFileSync(join(from, `${name}.svg`), "utf8").replace(/<title>.*?<\/title>/, "")
    // Poolside: one shape behind a mask that only fades its edge, and a clip to the whole canvas. These icons have one colour.
    .replace(/<mask\b.*?<\/mask>|<defs>.*?<\/defs>|<g (?:mask|clip-path)="[^"]*">|<\/g>/gs, "");
  const box = /viewBox="0 0 (\S+) (\S+)"/.exec(svg);
  const odd = /<(?!\/?(?:svg|path)\b)[^>]*>/.exec(svg);
  if (!box || odd || /transform=/.test(svg)) throw new Error(`${name}: unsupported ${odd?.[0] ?? "svg"}`);
  const evenOdd = /<svg[^>]*fill-rule="evenodd"/.test(svg);
  const paths = [...svg.matchAll(/<path\b([^>]*)>/g)].map(([, a]) => {
    const alpha = /(?:fill-)?opacity="([^"]+)"/.exec(a)?.[1];
    const rule = evenOdd || /fill-rule="evenodd"/.test(a) ? ' android:fillType="evenOdd"' : "";
    return `    <path android:fillColor="#FF000000"${alpha ? ` android:fillAlpha="${alpha}"` : ""}${rule} android:pathData="${plain(/\bd="([^"]+)"/.exec(a)[1])}" />\n`;
  });
  writeFileSync(join(to, `provider_${name}.xml`),
    `<!-- Written by tools/build-provider-icons.mjs. Licence: see NOTICE. -->\n<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="24dp" android:height="24dp" android:viewportWidth="${box[1]}" android:viewportHeight="${box[2]}">\n${paths.join("")}</vector>\n`);
}
console.log(`${ICONS.length} icons`);
