/**
 * Pinned ideas on a Beads board (openspec btw-side-chat D8 to D10). An idea is an issue labelled `pinned` with the
 * status `deferred`, so `bd ready` never offers it. Arguments go to `bd` as a list, never through a shell.
 */
import { execFile } from "node:child_process";
import { accessSync, constants, existsSync, readdirSync, realpathSync } from "node:fs";
import { basename, delimiter, dirname, join, resolve } from "node:path";

export const PIN_LABEL = "pinned";

/** The `bd` program on the PATH, or null (a chat on the phone has none). */
export function findBd(path = process.env.PATH ?? "") {
  for (const dir of path.split(delimiter).filter(Boolean)) {
    const file = join(dir, "bd");
    try {
      accessSync(file, constants.X_OK);
      return file;
    } catch {
      // not here
    }
  }
  return null;
}

const usable = (dir) => existsSync(join(dir, "metadata.json"));

function run(program, args, options) {
  return new Promise((done, failed) => {
    execFile(program, args, { timeout: 30_000, maxBuffer: 32 * 1024 * 1024, ...options }, (error, stdout, stderr) =>
      error ? failed(new Error(String(stderr || error.message).trim().split("\n")[0])) : done(stdout),
    );
  });
}

/** The board of the project at [cwd]; a worktree uses its main checkout's. Never one further up the disk. */
export async function boardOf(cwd) {
  const here = join(cwd, ".beads");
  if (usable(here)) return here;
  if (!existsSync(join(cwd, ".git"))) return null;
  try {
    const common = (await run("git", ["--no-optional-locks", "-C", cwd, "rev-parse", "--git-common-dir"], { timeout: 5000 })).trim();
    const main = join(dirname(realpathSync(resolve(cwd, common))), ".beads");
    return usable(main) ? main : null;
  } catch {
    return null;
  }
}

/** Projects under the code folder that have a board, for a chat whose own folder has none. */
export function boardProjects(root) {
  if (!root) return [];
  try {
    return readdirSync(root, { withFileTypes: true })
      .filter((d) => d.isDirectory() && !d.name.startsWith(".") && usable(join(root, d.name, ".beads")))
      .map((d) => d.name)
      .sort((a, b) => a.localeCompare(b));
  } catch {
    return [];
  }
}

export const boardName = (board) => basename(dirname(board));

export class Board {
  constructor(bd, dir) {
    this.bd = bd;
    this.dir = dir;
    this.name = boardName(dir);
  }

  async #json(args) {
    const out = await run(this.bd, [...args, "--json"], { cwd: dirname(this.dir), env: { ...process.env, BEADS_DIR: this.dir, NO_COLOR: "1" } });
    const data = JSON.parse(out.trim() || "null");
    return Array.isArray(data) ? data : data ? [data] : [];
  }

  /** Creates the issue and sets it aside. Leaves nothing behind when the second step fails. */
  async pin({ title, note, from, chat }) {
    const [made] = await this.#json([
      "create", `--title=${title}`, `--description=${note}`, "--type=feature", "--priority=3", `--labels=${PIN_LABEL}`,
      `--metadata=${JSON.stringify({ pinnedFrom: from, pinnedChat: chat })}`,
    ]);
    if (typeof made?.id !== "string") throw new Error("bd did not name the new issue");
    try {
      await this.#json(["update", made.id, "--status=deferred"]);
    } catch (error) {
      await this.remove(made.id).catch(() => {});
      throw error;
    }
    return made.id;
  }

  edit(id, { title, note }) {
    return this.#json(["update", id, `--title=${title}`, `--description=${note}`]);
  }

  remove(id) {
    return this.#json(["delete", id, "--force"]);
  }

  /** The ideas still set aside, newest first. */
  async list() {
    const rows = await this.#json(["--readonly", "list", "--status=deferred", `--label=${PIN_LABEL}`, "--limit=0"]);
    return rows
      .filter((i) => typeof i?.id === "string" && typeof i?.title === "string")
      .map((i) => ({
        id: i.id,
        title: i.title,
        note: typeof i.description === "string" ? i.description : "",
        at: Date.parse(i.created_at) || 0,
        from: typeof i.metadata?.pinnedFrom === "string" ? i.metadata.pinnedFrom : null,
        chat: typeof i.metadata?.pinnedChat === "string" ? i.metadata.pinnedChat : null,
      }))
      .sort((a, b) => b.at - a.at);
  }
}
