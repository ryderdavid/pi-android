#!/usr/bin/env node
/**
 * The builds in line (openspec show-builds-in-line), which the phone shows in Changes.
 *
 * Work is on main before it is listed or joins, and a build is made from exactly the latest main (openspec build-from-main).
 *
 *   node tools/build-line.mjs ready         this chat's work is on main and in no build yet (openspec send-ready-builds)
 *   node tools/build-line.mjs join          the owner has said yes to building it
 *   node tools/build-line.mjs leave [id]    it is not going out, or not now
 *   node tools/build-line.mjs list          who is in line, and who lacks what
 *   node tools/build-line.mjs forget        the last release was rebased, so nothing can contain it
 *
 * For the release script: start <pid> (prints the id, exit 3 when refused) and finish <id> ok|failed [number].
 */
import { basename } from "node:path";
import { Refused, agentDirOf, describe, enter, finish, forget, leave, markReady, nameOf, needClean, needLanded, needMain, start, whereabouts } from "../pi-remote-daemon/src/build-line.ts";

const [command, ...args] = process.argv.slice(2);
const dir = agentDirOf();
const here = () => whereabouts(process.cwd());
const landed = () => { const at = here(); needLanded(process.cwd(), at.commit); return at; };
/** Exactly the latest main, with nothing uncommitted. */
const latest = () => { const at = here(); needMain(process.cwd(), at.commit); needClean(process.cwd()); return at; };
const lacking = (missing) => missing.map((m) => nameOf(m) + (m.shipped ? ", which went out last" : ""));

try {
  switch (command) {
    case "ready": {
      const entry = markReady(dir, landed());
      console.log(`${nameOf(entry)} is listed as ready, as ${entry.id}. The owner sends it to a build from the phone.`);
      break;
    }
    case "join": {
      const { build, place, missing } = enter(dir, landed());
      console.log(`${nameOf(build)} is number ${place} in line for ${basename(build.project)}, as ${build.id}.`);
      if (missing.length) console.log(`It lacks ${lacking(missing).join(" and ")}. Bring that onto main first; the release is refused without it.`);
      break;
    }
    case "leave": {
      const build = leave(dir, args[0] ? null : here(), args[0]);
      console.log(`${nameOf(build)} is no longer listed.`);
      break;
    }
    case "list": {
      const { project } = here(), { shipped, builds, ready } = describe(dir, project);
      console.log(`${basename(project)}: last out ${shipped ? nameOf(shipped) : "unknown"}`);
      builds.forEach((b, i) => console.log(`${i + 1}. ${b.id} ${nameOf(b)} ${b.state === "running" ? "building" : "waiting"}${b.chat ? "" : ", outside a chat"}${b.missing.length ? `, lacks ${lacking(b.missing).join(" and ")}` : ""}`));
      for (const r of ready) console.log(`ready: ${r.id} ${nameOf(r)}`);
      break;
    }
    case "forget": {
      const out = forget(dir, here().project);
      console.log(out ? `${nameOf(out)} no longer has to be in the next release.` : "There was nothing to forget.");
      break;
    }
    case "start": console.log(start(dir, latest(), Number(args[0])).id); break;
    case "finish": finish(dir, args[0], args[1] === "ok", Date.now(), args[2], args[3]); break;
    default: console.error("Use ready, join, leave [id], list or forget."); process.exit(2);
  }
} catch (error) {
  if (!(error instanceof Refused)) throw error;
  console.error(error.message);
  process.exit(3);
}
