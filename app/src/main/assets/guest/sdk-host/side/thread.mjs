/**
 * The side chat's own data (openspec btw-side-chat): what is stored in the chat's file, and what the model is told
 * about the main conversation. Pure functions, no SDK.
 */

/** Custom entries of this type hold the side chat. Pi never sends custom entries to a model. */
export const SIDE_ENTRY = "studio.side";

const isItem = (i) => i && typeof i.id === "string" && ["owner", "side", "pin"].includes(i.role);

/** Rebuilds the side chat from a session's entries, in the order they were written. */
export function foldThread(entries) {
  let items = [];
  let seen = null;
  for (const entry of entries ?? []) {
    if (entry?.type !== "custom" || entry.customType !== SIDE_ENTRY) continue;
    const d = entry.data ?? {};
    if (d.op === "clear") {
      items = [];
      seen = null;
    } else if (d.op === "seen" && typeof d.id === "string") seen = d.id;
    else if (d.op === "item" && isItem(d.item)) {
      // An item written again replaces the earlier one: a pin that was edited or undone.
      const at = items.findIndex((i) => i.id === d.item.id);
      if (at < 0) items.push(d.item);
      else items[at] = d.item;
    }
  }
  return { items, seen };
}

/** The last thing the side chat said, which is what the owner may not have seen yet. */
export const lastAnswer = (items) => items.findLast((i) => i.role !== "owner")?.id ?? null;

/** What happened in the main chat since [told], or its end when it no longer continues [told] or is too long. */
export function newsSince(full, told, max) {
  if (told !== null && full === told) return null;
  const continued = told !== null && told !== "" && full.startsWith(told);
  const fresh = (continued ? full.slice(told.length) : full).trim();
  if (!fresh) return null;
  return { text: fresh.length > max ? fresh.slice(-max) : fresh, cut: fresh.length > max, continued };
}

/** The message a question becomes. The owner's words come last and unchanged. */
export function questionText({ news, file, earlier, about, question }) {
  const parts = [];
  if (news) {
    parts.push(
      `<main-chat part="${news.continued ? "since your last answer" : news.cut ? "the end of it" : "all of it"}">\n${news.text}\n</main-chat>` +
        (news.cut && file ? `\nThe earlier part is left out here. If you need it, search this file: ${file}` : ""),
    );
  }
  if (earlier?.length) parts.push(`<earlier-side-chat>\n${plainThread(earlier)}\n</earlier-side-chat>`);
  if (about) parts.push(`<about>\n${about}\n</about>\nThe owner's message is about this answer of yours.`);
  parts.push(parts.length ? `The owner says on the side:\n${question}` : question);
  return parts.join("\n\n");
}

/** The side chat as readable text, for the model and for bringing all of it back. */
export function plainThread(items, { owner = "Owner", side = "Side chat" } = {}) {
  return items
    .map((i) => {
      if (i.role === "pin") return i.pin?.state === "saved" ? `(Pinned for later as ${i.pin.issue}: ${i.pin.title})` : null;
      return i.text?.trim() ? `${i.role === "owner" ? owner : side}: ${i.text.trim()}` : null;
    })
    .filter(Boolean)
    .join("\n\n");
}

/** The thread without the pins and the words that asked for them: they are on the board already. */
export const withoutPins = (items) => items.filter((i, n) => i.role !== "pin" && !(i.role === "owner" && items[n + 1]?.role === "pin"));

export const clip = (text, max) => {
  const line = String(text ?? "").replace(/\s+/g, " ").trim();
  return line.length > max ? line.slice(0, max - 1).trimEnd() + "…" : line;
};
