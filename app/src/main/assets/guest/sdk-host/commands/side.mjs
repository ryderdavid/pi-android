/** The side chat (openspec btw-side-chat). Everything here answers with its state, or sends it as a `side` event. */
import { HostError, ERR, bool, optStr, str } from "../protocol.mjs";
import { SideChat } from "../side/chat.mjs";

export function register(reg, { controller }) {
  let chat = null;
  const side = () => (chat ??= new SideChat(controller));
  controller.onSideRebind = () => chat?.rebind();

  /** `bd` failures are the board's own words, not a fault of the host. */
  const board = async (work) => {
    try {
      return await work();
    } catch (error) {
      throw error instanceof HostError ? error : new HostError(ERR.REJECTED, String(error?.message ?? error));
    }
  };

  reg.add("side.state", () => side().state());
  reg.add("side.ask", (args) => side().ask(str(args, "text"), optStr(args, "about")));
  reg.add("side.stop", () => side().stop());
  reg.add("side.seen", async () => {
    await side().state();
    return side().seen();
  });
  reg.add("side.clear", () => side().clear());
  reg.add("side.digest", (args) => side().digest(bool(args, "whole", false)));
  reg.add("side.pins", () => board(() => side().pins()));
  reg.add("side.pinOn", (args) => board(() => side().pinOn(str(args, "id"), str(args, "project"))));
  reg.add("side.pinEdit", (args) => board(() => side().pinEdit(str(args, "id"), { title: str(args, "title"), note: optStr(args, "note") })));
  reg.add("side.pinUndo", (args) => board(() => side().pinUndo(str(args, "id"))));
}
