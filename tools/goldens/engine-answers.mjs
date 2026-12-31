// What the engine answers, for the goldens of the pages that ask it (openspec golden-screens):
//   env -i HOME=/tmp PATH="$PATH" node tools/goldens/engine-answers.mjs --pi <pi-coding-agent>
// It starts the app's own host in an empty folder with practice settings. `env -i` keeps the keys of whoever runs it out of the answers.
import { mkdirSync, writeFileSync } from "node:fs";
import { dirname, join, resolve } from "node:path";
import { fileURLToPath } from "node:url";
import { startHost } from "../sdk-host/client.mjs";

const repo = resolve(dirname(fileURLToPath(import.meta.url)), "../..");
if (Object.keys(process.env).some((k) => /KEY|TOKEN|SECRET/i.test(k))) throw new Error("Start it with env -i: a key is in the environment.");
const h = startHost({ hostEntry: join(repo, "app/src/main/assets/guest/sdk-host/main.mjs"), extraArgs: ["--pi-dir", resolve(process.argv[process.argv.indexOf("--pi") + 1])] });
const put = (at, text) => { mkdirSync(dirname(at), { recursive: true }); writeFileSync(at, typeof text === "string" ? text : JSON.stringify(text, null, 2)); };
const A = h.agentDir, W = h.work;
put(join(A, "settings.json"), { defaultProvider: "studio", defaultModel: "orion-large", defaultThinkingLevel: "medium" });
put(join(A, "models.json"), { providers: { studio: { name: "Studio", baseUrl: "http://127.0.0.1:9/v1", api: "openai-completions", apiKey: "practice", models: [
	{ id: "orion-large", name: "Orion Large", reasoning: true, input: ["text", "image"], contextWindow: 200000, maxTokens: 32000, cost: { input: 3, output: 15, cacheRead: 0.3, cacheWrite: 3.75 } },
	{ id: "orion-small", name: "Orion Small", reasoning: false, input: ["text"], contextWindow: 128000, maxTokens: 16000, cost: { input: 0.25, output: 1.25, cacheRead: 0.03, cacheWrite: 0.3 } }] } } });
put(join(A, "mcp.json"), { mcpServers: { calendar: { command: "npx", args: ["-y", "calendar-tools"], description: "Reads the practice calendar" }, weather: { type: "http", url: "https://weather.example/mcp", description: "Forecasts by place" } } });
put(join(A, "AGENTS.md"), "# House rules\n\n- Answer briefly.\n- Say what was tested.\n");
put(join(A, "skills/night-sky/SKILL.md"), "---\nname: night-sky\ndescription: Plan an evening with the telescope. Use for targets, times and the weather.\n---\n\n# Night sky\n\nStart with the Moon, then the planets.\n");
put(join(A, "skills/release-notes/SKILL.md"), "---\nname: release-notes\ndescription: Write what changed in plain words.\n---\n\n# Release notes\n\nOne line for each change.\n");
put(join(A, "prompts/review.md"), "---\ndescription: Look at the last change with fresh eyes\n---\n\nReview the last change: $@\n");
put(join(W, "AGENTS.md"), "# Reader\n\nAn offline reader for long articles.\n");
await h.waitFor(h.evt("host.ready")).catch(() => h.waitFor((f) => f.t === "evt" || f.t === "ready"));
const ready = await h.call("session.open", { cwd: W, trust: true }, 60_000).catch((e) => ({ ok: false, error: String(e) }));
await new Promise((r) => setTimeout(r, 2500));
const asked = [["host.hello"], ["auth.providers"], ["auth.credentials"], ["models.config.get"], ["models.scoped"], ["model.available"], ["catalog.tools"], ["catalog.flags"], ["catalog.diagnostics"], ["cache.status"], ["session.systemPrompt"], ["resources.list"], ["resources.loaded"], ["packages.list"], ["packages.updates"], ["mcp.servers"], ["mcp.list"], ["queue.messages"]];
const out = {};
for (const [cmd, args = {}] of asked) { const r = await h.call(cmd, args, 20_000).catch((e) => ({ ok: false, error: { message: String(e) } })); if (r.ok) out[cmd] = r.data ?? null; else console.log("no answer:", cmd, JSON.stringify(r.error).slice(0, 160)); }
h.stop();
// Neither of the two servers exists. One of them is shown connected, and the other as one that does not answer.
for (const m of out["mcp.list"]?.servers ?? []) if (m.name === "calendar") Object.assign(m, { state: "connected", tools: ["list_events", "add_event", "find_time"], error: undefined }); else m.error = "The server did not answer.";
// The folders of this run become those of the phone.
const real = (p) => p.replace(/^\/var\//, "/private/var/");
let text = JSON.stringify(out, null, 1);
text = text.replace(/~\/sdk-host-\w+\/agent/g, "~/.pi/agent").replace(/~\/sdk-host-\w+\/work/g, "~/reader");
for (const [from, to] of [[A, "/root/.pi/agent"], [W, "/root/reader"], [h.root, "/root"]]) for (const f of [real(from), from]) text = text.replaceAll(f, to);
put(join(repo, "app/src/androidTest/assets/goldens/engine.json"), text + "\n");
console.log("opened:", ready.ok, "answers:", Object.keys(out).length, "size:", text.length);
if (/\/Users\/|ryder/i.test(text)) { console.log("PRIVATE PATH IN IT:", text.match(/.{40}(\/Users\/|ryder).{60}/i)?.[0]); process.exit(1); }
process.exit(0);
