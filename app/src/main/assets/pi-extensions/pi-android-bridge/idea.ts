/**
 * Idea mode (openspec unify-chat-into-idea-mode D1): a per-conversation switch that only changes what the
 * model is taught. On: the visuals guidance (`pi-ui` blocks, `a2ui` surfaces, Mermaid, maths) is appended to
 * the system prompt. Off: nothing is added. No tool is added, removed or restricted here.
 *
 * Shared by the two hosts that teach it: `pi-android-bridge` on the device and the Mac Studio daemon's
 * `idea-extension.mjs`. Only erasable TypeScript, so Node can import it without a build step.
 *
 *  - `/idea [on|off]` sets the mode (no argument toggles). Extension commands run before the SDK checks for a
 *    streaming turn, so this works mid-turn without queueing a message; the change applies from the next turn.
 *  - The state is a session entry (`idea.mode`), so it belongs to the conversation: reopening, reattaching,
 *    a daemon handover and a fork all see the same value. A conversation that never toggled uses the default.
 *  - The state is published as the extension status `idea` (`on` / `off`). The app draws the bulb from that
 *    status; no status means a host without Idea mode, and no bulb.
 */
import type { ExtensionAPI, ExtensionContext } from "@earendil-works/pi-coding-agent";

export const IDEA_ENTRY = "idea.mode";
export const IDEA_STATUS = "idea";

export interface IdeaOptions {
	/** The mode of a conversation that has never been toggled. */
	defaultOn: boolean;
	/** The text appended to the system prompt while the mode is on. Called once per turn. */
	prompt: () => string;
}

type EntryLike = { type?: string; customType?: string; data?: unknown };

/** The last stored mode on [entries] (a branch, root first), or undefined when it was never set. */
export function storedIdea(entries: readonly EntryLike[]): boolean | undefined {
	for (let i = entries.length - 1; i >= 0; i--) {
		const entry = entries[i];
		if (entry?.type !== "custom" || entry.customType !== IDEA_ENTRY) continue;
		const on = (entry.data as { on?: unknown } | undefined)?.on;
		if (typeof on === "boolean") return on;
	}
	return undefined;
}

/** The requested mode for `/idea [args]`, or undefined for an argument it does not understand. */
export function parseIdeaArgs(args: string, current: boolean): boolean | undefined {
	const value = args.trim().toLowerCase();
	if (value === "" || value === "toggle") return !current;
	if (value === "on" || value === "true" || value === "1") return true;
	if (value === "off" || value === "false" || value === "0") return false;
	return undefined;
}

export function registerIdeaMode(pi: ExtensionAPI, options: IdeaOptions): void {
	let on = options.defaultOn;
	const publish = (ctx: ExtensionContext) => ctx.ui.setStatus(IDEA_STATUS, on ? "on" : "off");

	pi.on("session_start", (_event, ctx) => {
		on = storedIdea(ctx.sessionManager.getBranch()) ?? options.defaultOn;
		publish(ctx);
	});

	pi.registerCommand("idea", {
		description: "Idea mode: draw comparisons, flows, charts and sketches where they help (on, off, or toggle)",
		getArgumentCompletions: (prefix) =>
			["on", "off"].filter((v) => v.startsWith(prefix.trim().toLowerCase())).map((v) => ({ value: v, label: v })),
		handler: async (args, ctx) => {
			const next = parseIdeaArgs(args, on);
			if (next === undefined) {
				ctx.ui.notify("Usage: /idea [on|off]", "warning");
				return;
			}
			if (next !== on) {
				on = next;
				pi.appendEntry(IDEA_ENTRY, { on });
			}
			publish(ctx);
		},
	});

	pi.on("before_agent_start", (event) => (on ? { systemPrompt: `${event.systemPrompt}\n\n${options.prompt()}` } : undefined));
}
