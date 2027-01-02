/**
 * The colours of the pictures (openspec mocks-from-today D1). The reference phone gives its screen in Display P3. Without the profile those
 * numbers are too grey for everybody who reads them as sRGB, so they are converted: both spaces share their curve, and the rest is one matrix.
 */
import { spawnSync } from "node:child_process";
import { writeFileSync } from "node:fs";

const P3_TO_SRGB = [
	[1.2249401762805598, -0.2249401762805600, 0],
	[-0.0420569547096882, 1.0420569547096881, 0],
	[-0.0196375545903344, -0.0786360455506319, 1.0982736001409663],
];
const LINEAR = Float64Array.from({ length: 256 }, (_, i) => { const v = i / 255; return v <= 0.04045 ? v / 12.92 : ((v + 0.055) / 1.055) ** 2.4; });
const curve = (v) => { const c = Math.min(1, Math.max(0, v)); return Math.round(255 * (c <= 0.0031308 ? c * 12.92 : 1.055 * c ** (1 / 2.4) - 0.055)); };
/** One colour, as 0xRRGGBB. */
export const toSrgb = (p3) => {
	const r = LINEAR[p3 >> 16 & 255], g = LINEAR[p3 >> 8 & 255], b = LINEAR[p3 & 255];
	const [x, y, z] = P3_TO_SRGB.map((m) => curve(m[0] * r + m[1] * g + m[2] * b));
	return x << 16 | y << 8 | z;
};
/** All pixels of an rgb24 picture, in place. A screen has few colours, so each is calculated once. */
export function convert(rgb) {
	const known = new Map();
	for (let i = 0; i < rgb.length; i += 3) {
		const from = rgb[i] << 16 | rgb[i + 1] << 8 | rgb[i + 2]; let to = known.get(from);
		if (to === undefined) known.set(from, to = toSrgb(from));
		rgb[i] = to >> 16; rgb[i + 1] = to >> 8 & 255; rgb[i + 2] = to & 255;
	}
	return rgb;
}

export function pixels(file) {
	const r = spawnSync("ffmpeg", ["-v", "error", "-i", file, "-f", "image2pipe", "-c:v", "ppm", "-pix_fmt", "rgb24", "-"], { maxBuffer: 1 << 28 });
	if (r.status) throw new Error(`Cannot read ${file}: ${r.stderr}`);
	// P6, width and height, 255: one line each.
	let at = 0; const head = []; while (head.length < 3) { const end = r.stdout.indexOf(10, at); head.push(r.stdout.toString("latin1", at, end)); at = end + 1; }
	const [width, height] = head[1].split(" ").map(Number);
	return { width, height, rgb: r.stdout.subarray(at) };
}
export const ppm = ({ width, height, rgb }) => Buffer.concat([Buffer.from(`P6\n${width} ${height}\n255\n`), rgb]);
/** Writes [file] again in sRGB, without a profile: numbers without one are sRGB. */
export function pngToSrgb(file) {
	const p = pixels(file); convert(p.rgb);
	const r = spawnSync("ffmpeg", ["-v", "error", "-f", "image2pipe", "-c:v", "ppm", "-i", "-", "-f", "image2pipe", "-c:v", "png", "-pix_fmt", "rgb24", "-"], { input: ppm(p), maxBuffer: 1 << 28 });
	if (r.status) throw new Error(`Cannot write ${file}: ${r.stderr}`);
	writeFileSync(file, r.stdout);
}
