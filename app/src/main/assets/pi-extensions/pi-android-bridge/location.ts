/**
 * On-demand phone location tool (`get_location`), shared by the Mac Studio daemon
 * (`pi-remote-daemon/src/idea-extension.mjs`) and the on-device `pi-android-bridge` extension.
 *
 * Emits `device:location` on `pi.events` (handled by `sdk-host/commands/ui.mjs` via `hub.ask`),
 * so it works identically over both local PRoot/Termux and remote Mac Studio WebSocket sessions,
 * with zero background polling and zero external dependencies.
 */
import type { ExtensionAPI } from "@earendil-works/pi-coding-agent";

const LOCATION_TIMEOUT_MS = 30_000;

const LocationParams = {
	type: "object",
	properties: {
		precise: {
			type: "boolean",
			description: "Request precise GPS coordinates instead of coarse city-level location (default false).",
		},
	},
	additionalProperties: false,
} as const;

let seq = 0;

interface LocationBusRequest {
	requestId: string;
	precise: boolean;
	timeoutMs: number;
	signal?: AbortSignal;
	claimed: boolean;
}

interface LocationBusResult {
	requestId?: string;
	value?: unknown;
}

export function registerLocationTool(pi: ExtensionAPI): void {
	pi.registerTool({
		name: "get_location",
		label: "Location",
		description:
			"Get the owner's current location from their phone app (city, region, country, coordinates, accuracy, and time zone). " +
			"Call this when the owner asks about local weather, nearby places, local time, or anything that depends on where they are.",
		promptSnippet: "Get the owner's current location (city, region, country, coordinates, time zone) from their phone",
		annotations: { readOnlyHint: true, destructiveHint: false, openWorldHint: false },
		parameters: LocationParams as any,
		async execute(_toolCallId, params, signal) {
			if (signal?.aborted) throw new Error("Location request cancelled.");
			const precise = Boolean((params as { precise?: unknown } | undefined)?.precise);
			const requestId = `loc_${Date.now()}_${++seq}`;

			const value = await new Promise<unknown>((resolve, reject) => {
				let settled = false;
				let timer: ReturnType<typeof setTimeout> | undefined;
				const finish = (fn: () => void) => {
					if (settled) return;
					settled = true;
					if (timer) clearTimeout(timer);
					off();
					signal?.removeEventListener("abort", onAbort);
					fn();
				};
				const onAbort = () => finish(() => reject(new Error("Location request cancelled.")));
				const off = pi.events.on("device:location:result", (data: unknown) => {
					const res = data as LocationBusResult | null;
					if (!res || res.requestId !== requestId) return;
					finish(() => resolve(res.value));
				});
				signal?.addEventListener("abort", onAbort, { once: true });
				timer = setTimeout(() => finish(() => resolve(null)), LOCATION_TIMEOUT_MS + 1_000);
				timer.unref?.();

				const req: LocationBusRequest = {
					requestId,
					precise,
					timeoutMs: LOCATION_TIMEOUT_MS,
					signal,
					claimed: false,
				};
				pi.events.emit("device:location", req);
				if (!req.claimed) {
					finish(() => reject(new Error("Phone location bridge is not available in this host.")));
				}
			});

			if (value == null || typeof value !== "object") {
				throw new Error(
					"Phone did not respond to the location request (the app may be disconnected or not yet updated with location support).",
				);
			}
			const record = value as Record<string, unknown>;
			if (record.ok === false) {
				const reason =
					(typeof record.message === "string" && record.message) ||
					(typeof record.error === "string" && record.error) ||
					"Location unavailable on the phone.";
				throw new Error(reason);
			}
			return {
				content: [{ type: "text", text: JSON.stringify(record) }],
				details: record,
			};
		},
	});
}
