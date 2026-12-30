#!/usr/bin/env node
/**
 * Screens are built from shared parts (openspec share-composer-parts).
 *
 * Code outside `ui/components` and `ui/theme` may not draw its own shadows, gradients, colours, text sizes,
 * corner radii, text fields, stock Material controls, scrims or spacing that has a name in PiSpacing. What was there when this guard was added is recorded
 * per file in ui-consistency-baseline.json; a new file starts at zero, and a record can only go down.
 *
 *   node tools/check-ui-consistency.mjs            check
 *   node tools/check-ui-consistency.mjs --update   lower the record after replacing something; never raises it
 *
 * A deliberate exception is written where it is made, on the line or the one above:
 *   // ui-check: allow corner: the notch of the fold has this radius
 * A renamed file keeps its record: rename its key in the JSON.
 */
import { readFileSync, readdirSync, writeFileSync } from "node:fs";
import { join, relative, resolve } from "node:path";
import { fileURLToPath } from "node:url";

export const RULES = {
  shadow: { find: /\.(?:shadow|dropShadow|innerShadow)\s*\(/g, use: "piSurface, piInteractiveSurface, piFloatingCapsule or PiComposerShell" },
  gradient: { find: /\bBrush\s*\.\s*\w*[gG]radient\s*\(/g, use: "PiEdgeScrim, piCeramicSurface or piAccentOrb" },
  colour: { find: /\bColor\s*\(\s*0x/g, use: "PiTheme.palette or MaterialTheme.colorScheme" },
  "text-size": { find: /\bfontSize\s*=\s*[\d.]+\.sp\b/g, use: "a PiType role" },
  corner: { find: /\b(?:RoundedCornerShape|CutCornerShape)\s*\([^()]*\d\s*\.dp/g, use: "PiShapes" },
  "text-field": { find: /\b(?:BasicTextField|BasicSecureTextField|OutlinedTextField|TextField)\s*\(/g, use: "PiTextField, PiSearchField or PiComposerField" },
  // openspec floating-pages: one page for everything that passes behind floating parts, and the names that spacing already has.
  scrim: { find: /\bPi(?:Edge|Dock)Scrim\s*\(/g, use: "PiFloatingPage, which places the fades" },
  // openspec mocks-are-specs D10: a circle's ring belongs to whatever draws the circle, which knows its middle and its size.
  ring: { find: /\.border\s*\((?:[^()]|\([^()]*\))*\bCircleShape\b/g, use: "the shared part that draws the circle, and give it the state" },
  spacing: { find: /\b(?:padding|spacedBy)\s*\((?:[^()]|\([^()]*\))*?(?<![\w.])(?:2|4|6|8|10|12|14|18)\.dp\b/g, use: "PiSpacing (tiny 2, small 4, gutter 6, inline 8, inner 10, cardPadding 12, pageHorizontal 14, unit 18)" },
  material: {
    find: /^import androidx\.compose\.material3\.(?:Button|TextButton|OutlinedButton|FilledTonalButton|ElevatedButton|IconButton|Card|OutlinedCard|ElevatedCard|AlertDialog|BasicAlertDialog|ModalBottomSheet|Switch|Slider|Checkbox|FloatingActionButton|TopAppBar|AssistChip|FilterChip|SuggestionChip|CircularProgressIndicator|LinearProgressIndicator)$/gm,
    use: "the Pi control of the same kind in ui/components (PiPrimaryButton, PiCard, PiDialog, PiSheet, PiSwitch, PiChip, PiSpinner)",
  },
};
/** Nothing of these is on record: each one says why it is there (openspec mocks-are-specs D10). */
const NEVER = new Set(["scrim"]);
const EXEMPT = ["app/src/main/kotlin/app/pi/ui/components/", "app/src/main/kotlin/app/pi/ui/theme/"];

/** Comments and text do not draw anything. Their characters become spaces, so that lines keep their numbers. */
function code(source) {
  return source.replace(/\/\*[\s\S]*?\*\/|\/\/[^\n]*|"""[\s\S]*?"""|"(?:\\.|[^"\\\n])*"/g, (m) => m.replace(/[^\n]/g, " "));
}

/** What a file draws by itself: `[{rule, line}]`, and exceptions that do not say why. */
export function scan(source) {
  const lines = source.split("\n"), bare = code(source), found = [], problems = [];
  const excused = (line, rule) => [lines[line - 1], lines[line - 2]].some((l) => {
    const m = /\/\/ ui-check: allow ([\w-]+)(?::\s*(.*))?$/.exec(l ?? "");
    return m?.[1] === rule && (m[2] ?? "").trim().length >= 8;
  });
  lines.forEach((l, i) => {
    const m = /\/\/ ui-check: allow ([\w-]+)?(?::\s*(.*))?$/.exec(l);
    if (!m) return;
    if (!RULES[m[1]]) problems.push({ line: i + 1, text: `unknown rule "${m[1] ?? ""}"` });
    else if ((m[2] ?? "").trim().length < 8) problems.push({ line: i + 1, text: `an exception needs its reason: // ui-check: allow ${m[1]}: <why>` });
  });
  for (const [rule, { find }] of Object.entries(RULES)) {
    for (const m of bare.matchAll(find)) {
      const line = bare.slice(0, m.index).split("\n").length;
      if (!excused(line, rule)) found.push({ rule, line });
    }
  }
  return { found, problems };
}

/** Compares `{file: source}` with the record. */
export function compare(sources, baseline) {
  const errors = [], lower = [], counts = {};
  for (const [file, source] of Object.entries(sources)) {
    const { found, problems } = scan(source);
    for (const p of problems) errors.push(`${file}:${p.line}: ${p.text}`);
    for (const rule of Object.keys(RULES)) {
      const here = found.filter((f) => f.rule === rule), had = NEVER.has(rule) ? 0 : (baseline[file]?.[rule] ?? 0);
      if (here.length) (counts[file] ??= {})[rule] = here.length;
      if (here.length > had)
        errors.push(`${file}: ${here.length} × own ${rule}, ${had} recorded (lines ${here.map((f) => f.line).join(", ")}). Use ${RULES[rule].use}.`);
      else if (here.length < had) lower.push(`${file}: ${rule} ${had} → ${here.length}`);
    }
  }
  for (const file of Object.keys(baseline)) if (!(file in sources)) lower.push(`${file}: gone`);
  return { errors, lower, counts };
}

function sourcesIn(repo) {
  const out = {};
  const walk = (dir) => {
    for (const e of readdirSync(dir, { withFileTypes: true })) {
      const path = join(dir, e.name), name = relative(repo, path);
      if (e.isDirectory()) { if (!EXEMPT.includes(name + "/")) walk(path); }
      else if (e.name.endsWith(".kt")) out[name] = readFileSync(path, "utf8");
    }
  };
  walk(join(repo, "app/src/main/kotlin/app/pi"));
  return out;
}

if (process.argv[1] && resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
  const repo = resolve(fileURLToPath(new URL("..", import.meta.url))), record = join(repo, "tools/ui-consistency-baseline.json");
  const { errors, lower, counts } = compare(sourcesIn(repo), JSON.parse(readFileSync(record, "utf8")));
  if (errors.length) {
    console.error("ui-consistency: FAILED\n  " + errors.join("\n  "));
    console.error("\nNo shared part fits? Add one to ui/components or ui/theme and use it from there, or write the reason:\n  // ui-check: allow <rule>: <why>");
    process.exit(1);
  }
  const total = Object.values(counts).flatMap((c) => Object.values(c)).reduce((a, b) => a + b, 0);
  if (lower.length && process.argv.includes("--update")) {
    writeFileSync(record, JSON.stringify(Object.fromEntries(Object.entries(counts).sort(([a], [b]) => (a < b ? -1 : 1))), null, 1) + "\n");
    console.log(`ui-consistency: record lowered to ${total}\n  ` + lower.join("\n  "));
  } else if (lower.length) {
    console.error("ui-consistency: fewer than recorded, which is good. Keep it that way: node tools/check-ui-consistency.mjs --update\n  " + lower.join("\n  "));
    process.exit(1);
  } else console.log(`ui-consistency: OK (nothing new drawn by hand; ${total} recorded uses in ${Object.keys(counts).length} older files)`);
}
