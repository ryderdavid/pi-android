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

/** The outline's bounds: `[left, top, right, bottom]`. Curves and arcs are followed in small steps. */
function bounds(d) {
  const xs = [], ys = [], at = (x, y) => { xs.push(x); ys.push(y); };
  let x = 0, y = 0, sx = 0, sy = 0, cx = 0, cy = 0, last = "";
  const curve = (p) => { for (let i = 1; i <= 64; i++) { const t = i / 64, u = 1 - t; at(...[0, 1].map((k) => u ** 3 * p[0][k] + 3 * u * u * t * p[1][k] + 3 * u * t * t * p[2][k] + t ** 3 * p[3][k])); } };
  const arc = (rx, ry, turn, large, sweep, X, Y) => {
    const f = (turn * Math.PI) / 180, c = Math.cos(f), s = Math.sin(f), dx = (x - X) / 2, dy = (y - Y) / 2, px = c * dx + s * dy, py = c * dy - s * dx;
    rx = Math.abs(rx); ry = Math.abs(ry);
    if (!rx || !ry || (!dx && !dy)) return at(X, Y);
    const grow = Math.sqrt(Math.max(1, (px / rx) ** 2 + (py / ry) ** 2)); rx *= grow; ry *= grow;
    const k = (large === sweep ? -1 : 1) * Math.sqrt(Math.max(0, (rx * ry) ** 2 / ((rx * py) ** 2 + (ry * px) ** 2) - 1));
    const ox = (k * rx * py) / ry, oy = (-k * ry * px) / rx, from = Math.atan2((py - oy) / ry, (px - ox) / rx);
    let by = Math.atan2((-py - oy) / ry, (-px - ox) / rx) - from;
    if (sweep && by < 0) by += 2 * Math.PI; if (!sweep && by > 0) by -= 2 * Math.PI;
    for (let i = 1; i <= 64; i++) { const a = from + (by * i) / 64, u = rx * Math.cos(a) + ox, v = ry * Math.sin(a) + oy; at(c * u - s * v + (x + X) / 2, s * u + c * v + (y + Y) / 2); }
  };
  for (const [, cmd, rest] of plain(d).matchAll(/([a-z])([^a-z]*(?:e[-+]?\d+[^a-z]*)*)/gi)) {
    const low = cmd.toLowerCase(), rel = cmd === low, n = { m: 2, l: 2, h: 1, v: 1, c: 6, s: 4, q: 4, t: 2, a: 7, z: 0 }[low], v = rest.trim() ? rest.trim().split(/\s+/).map(Number) : [];
    if (low === "z") { x = sx; y = sy; last = low; continue; }
    for (let i = 0; i < v.length; i += n) {
      const a = v.slice(i, i + n), P = (j) => [a[j] + (rel ? x : 0), a[j + 1] + (rel ? y : 0)];
      let end = low === "h" ? [a[0] + (rel ? x : 0), y] : low === "v" ? [x, a[0] + (rel ? y : 0)] : P(n - 2);
      const back = (kind) => (kind.includes(last) ? [2 * x - cx, 2 * y - cy] : [x, y]);
      if (low === "c" || low === "s") { const one = low === "c" ? P(0) : back("cs"), two = P(n - 4); curve([[x, y], one, two, end]); [cx, cy] = two; }
      else if (low === "q" || low === "t") { const q = low === "q" ? P(0) : back("qt"), to = (p) => [0, 1].map((k) => p[k] + (2 / 3) * (q[k] - p[k])); curve([[x, y], to([x, y]), to(end), end]); [cx, cy] = q; }
      else if (low === "a") arc(a[0], a[1], a[2], a[3], a[4], ...end);
      else at(...end);
      [x, y] = end;
      if (low === "m" && i === 0) [sx, sy] = end;
      last = low;
    }
  }
  return [Math.min(...xs), Math.min(...ys), Math.max(...xs), Math.max(...ys)];
}

const fits = [];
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
  const all = [...svg.matchAll(/<path\b[^>]*?\bd="([^"]+)"/g)].map(([, d]) => bounds(d)), side = Number(box[1]);
  const [l, t] = [0, 1].map((i) => Math.min(...all.map((b) => b[i]))), [r, b] = [2, 3].map((i) => Math.max(...all.map((e) => e[i])));
  const w = r - l, h = b - t, room = Math.max((Math.sqrt(w * h) + Math.max(w, h)) / 2 / 0.91, w, h), f = (n) => `${(Math.round(n * 1000) / 1000 || 0).toFixed(3)}f`;
  fits.push(`    R.drawable.provider_${name} to PiLogoFit(${f(side / room)}, ${f(0.5 - (l + r) / 2 / side)}, ${f(0.5 - (t + b) / 2 / side)}),\n`);
  writeFileSync(join(to, `provider_${name}.xml`),
    `<!-- Written by tools/build-provider-icons.mjs. Licence: see NOTICE. -->\n<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="24dp" android:height="24dp" android:viewportWidth="${box[1]}" android:viewportHeight="${box[2]}">\n${paths.join("")}</vector>\n`);
}
writeFileSync(join(resolve(to, "../../kotlin/app/pi/ui/components"), "PiLogoFits.kt"), `package app.pi.ui.components

import app.pi.R

/**
 * What evens a logo out beside others (openspec pinned-model-tiles D4): how much larger to draw it, and how far to move it
 * first, in parts of its size. Its outline is then centred and halfway between equal width and equal area.
 */
internal class PiLogoFit(val scale: Float, val x: Float, val y: Float)

/** Written by tools/build-provider-icons.mjs from the outlines. */
internal val PiLogoFits: Map<Int, PiLogoFit> = mapOf(
${fits.join("")})
`);
console.log(`${ICONS.length} icons`);
