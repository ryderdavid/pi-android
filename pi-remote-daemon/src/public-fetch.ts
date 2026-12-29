// Fetches from the public web only: https, no private address at any step, and never more than asked for (openspec load-card-pictures D3; from pi-spaces).
import { lookup } from "node:dns";
import { get } from "node:https";
import { BlockList, isIP } from "node:net";
import { brotliDecompressSync, gunzipSync, inflateSync } from "node:zlib";

export class FetchError extends Error {
	readonly status: number;
	/** How long the server asks to wait, when it says. */
	readonly waitMs: number | undefined;
	constructor(message: string, status = 0, waitMs?: number) {
		super(message);
		this.status = status;
		this.waitMs = waitMs;
	}
}

const blocked = new BlockList();
for (const [net, bits] of [["0.0.0.0", 8], ["10.0.0.0", 8], ["100.64.0.0", 10], ["127.0.0.0", 8], ["169.254.0.0", 16], ["172.16.0.0", 12], ["192.0.0.0", 24], ["192.0.2.0", 24], ["192.168.0.0", 16], ["198.18.0.0", 15], ["198.51.100.0", 24], ["203.0.113.0", 24], ["224.0.0.0", 3]] as const) blocked.addSubnet(net, bits, "ipv4");
/** Public unicast is 2000::/3; everything else in IPv6 is local, reserved or a way around the list above. */
const publicV6 = new BlockList();
publicV6.addSubnet("2000::", 3, "ipv6");
const tunnels = new BlockList();
for (const [net, bits] of [["2001::", 23], ["2001:db8::", 32], ["2002::", 16]] as const) tunnels.addSubnet(net, bits, "ipv6");
export function isPublic(address: string): boolean {
	const v = isIP(address);
	if (v === 4) return !blocked.check(address, "ipv4");
	return v === 6 && publicV6.check(address, "ipv6") && !tunnels.check(address, "ipv6");
}

const PACKED: Record<string, typeof gunzipSync> = { gzip: gunzipSync, "x-gzip": gunzipSync, br: brotliDecompressSync, deflate: inflateSync };
/** Some servers pack a page although nobody asked. Unpacked it may be no larger than [max] either. */
export function unpacked(body: Buffer, encoding: string | undefined, max: number): Buffer {
	const open = PACKED[String(encoding ?? "").trim().toLowerCase()];
	if (!open) return body;
	try {
		return open(body, { maxOutputLength: max });
	} catch (error) {
		throw new FetchError((error as NodeJS.ErrnoException).code === "ERR_BUFFER_TOO_LARGE" ? "It is too large." : "It could not be unpacked.");
	}
}

export type Fetched = { body: Buffer; type: string; url: string };
export type Fetcher = (url: string, max: number, signal?: AbortSignal) => Promise<Fetched>;

const AGENT = "Mozilla/5.0 (compatible; PiStudio)";

export const fetchPublic: Fetcher = async (address, max, signal) => {
	let url = new URL(address);
	for (let hop = 0; hop < 5; hop++) {
		if (url.protocol !== "https:" || url.username || url.password || (url.port && url.port !== "443")) throw new FetchError("Only plain https addresses are fetched.");
		const host = url.hostname.replace(/^\[|\]$/g, "");
		if (isIP(host) && !isPublic(host)) throw new FetchError("That address is not on the public web.");
		const step = await new Promise<Fetched | { next: string }>((resolve, reject) => {
			const request = get(
				url,
				{
					headers: { "user-agent": AGENT, accept: "image/*" }, signal, timeout: 20_000,
					// The address that was checked is the one that is used.
					lookup: (name, options, done) =>
						lookup(name, { ...options, all: true }, (error, found) => {
							if (error) return done(error, "", 4);
							const list = found as unknown as { address: string; family: number }[];
							if (!list.length || !list.every((a) => isPublic(a.address))) return done(new FetchError("That address is not on the public web."), "", 4);
							if ((options as { all?: boolean }).all) (done as unknown as (e: null, a: typeof list) => void)(null, list);
							else done(null, list[0]!.address, list[0]!.family);
						}),
				},
				(response) => {
					const status = response.statusCode ?? 0;
					if (status >= 300 && status < 400 && response.headers.location) {
						response.resume();
						return resolve({ next: response.headers.location });
					}
					if (status !== 200) {
						response.resume();
						const wait = Number(response.headers["retry-after"]);
						return reject(new FetchError(`The server answered ${status}.`, status, Number.isFinite(wait) && wait > 0 ? wait * 1000 : undefined));
					}
					const parts: Buffer[] = [];
					let size = 0;
					response.on("data", (part: Buffer) => {
						size += part.length;
						if (size > max) response.destroy(new FetchError("It is too large."));
						else parts.push(part);
					});
					response.on("end", () => {
						try {
							resolve({ body: unpacked(Buffer.concat(parts), response.headers["content-encoding"], max), type: String(response.headers["content-type"] ?? ""), url: url.href });
						} catch (error) {
							reject(error);
						}
					});
					response.on("error", reject);
				},
			);
			request.on("timeout", () => request.destroy(new FetchError("The server did not answer in time.")));
			request.on("error", reject);
		});
		if (!("next" in step)) return step;
		url = new URL(step.next, url);
	}
	throw new FetchError("Too many redirects.");
};
