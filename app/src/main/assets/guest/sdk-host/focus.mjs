/**
 * A session that is about one thing (openspec add-research-tab D6): packages, skills and instructions of other work are
 * not loaded, by name. What is on no list is loaded, so a new package is there until someone puts it on one.
 *   --without-package <name>   --without-skill <name or start*>   --own-instructions (only those in its own folder)
 */
import { relative, isAbsolute, basename } from "node:path";

/** `npm:@a/b@1.0.0` → `@a/b`, `../packages/pi-beads` → `pi-beads`, `git:host/a/b@v1` → `b`. */
export function packageName(entry) {
  const source = String(typeof entry === "string" ? entry : entry?.source ?? "");
  if (source.startsWith("npm:")) return source.slice(4).replace(/(.)@[^@/]*$/, "$1");
  return basename(source.replace(/^git:/, "").replace(/(.)@[^@/]*$/, "$1").replace(/\/+$/, "").replace(/\.git$/, ""));
}

const names = (list) => (value) => list.some((n) => (n.endsWith("*") ? value.startsWith(n.slice(0, -1)) : value === n));

/**
 * The settings as this session sees them. Nothing is written to the owner's file, and what is hidden could be lost by a
 * write of the whole list, so packages cannot be changed from here.
 */
export function withoutPackages(settingsManager, list) {
  if (!list.length) return settingsManager;
  const left = names(list);
  const see = (settings) => (Array.isArray(settings?.packages) ? { ...settings, packages: settings.packages.filter((p) => !left(packageName(p))) } : settings);
  for (const get of ["getGlobalSettings", "getProjectSettings"]) {
    const all = settingsManager[get].bind(settingsManager);
    settingsManager[get] = () => see(all());
  }
  const every = settingsManager.getPackages.bind(settingsManager);
  settingsManager.getPackages = () => every().filter((p) => !left(packageName(p)));
  for (const set of ["setPackages", "setProjectPackages"]) settingsManager[set] = () => { throw new Error("Packages are changed in a coding chat, not in Research."); };
  return settingsManager;
}

/** For the SDK's resource loader. */
export function focusOptions(cfg, cwd) {
  const skill = names(cfg.withoutSkills ?? []);
  const inside = (path) => { const way = relative(cwd, path); return !!way && !way.startsWith("..") && !isAbsolute(way); };
  return {
    ...(cfg.withoutSkills?.length ? { skillsOverride: (base) => ({ ...base, skills: base.skills.filter((s) => !skill(s.name)) }) } : {}),
    ...(cfg.ownInstructions ? { agentsFilesOverride: (base) => ({ ...base, agentsFiles: base.agentsFiles.filter((f) => inside(f.path)) }) } : {}),
  };
}
