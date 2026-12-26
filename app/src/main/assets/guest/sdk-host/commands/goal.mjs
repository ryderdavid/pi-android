/**
 * The goal of `pi-goal-loop` (openspec goal-card D2): what that extension saved and said on the active branch
 * since the goal was last set. The phone loads only the newest part of a chat, and a long run leaves the goal
 * further back. Records keep the shape of the session file; what they mean is decided in the app (`GoalRules`).
 */
const GOAL = "goal";
/** The newest records are enough to say where a goal stands. */
const KEEP = 24;

const isGoal = (entry) => (entry?.type === "custom" || entry?.type === "custom_message") && entry.customType === GOAL;

export function goalRecords(branch) {
  const found = [];
  for (let i = branch.length - 1; i >= 0; i--) {
    const entry = branch[i];
    if (!isGoal(entry)) continue;
    found.push(entry);
    // The message that set the goal is right behind the entry that saved it.
    if (entry.type === "custom" && found.at(-2)?.details?.kind === "set") break;
    if (found.length >= KEEP) break;
  }
  found.reverse();
  // The goal can be pages long and is saved after every run: only the last copy travels.
  const last = found.findLastIndex((entry) => entry.type === "custom" && entry.data);
  return found.map((entry, i) => {
    const { type, id, timestamp, customType } = entry;
    if (type === "custom_message") return { type, id, timestamp, customType, content: entry.content, details: entry.details };
    if (!entry.data || i === last) return { type, id, timestamp, customType, data: entry.data ?? null };
    const { condition: _said, ...data } = entry.data;
    return { type, id, timestamp, customType, data };
  });
}

/** What the extension's line above the input says now: a client that joins later is not sent it again. */
function goalLine(surfaces) {
  try {
    const line = surfaces.byId.get(surfaces.byKey.get(`widget:${GOAL}`))?.component.render(200)?.[0];
    return typeof line === "string" ? line : null;
  } catch {
    return null;
  }
}

export function register(reg, { controller, surfaces }) {
  reg.add("goal.get", () => ({
    records: goalRecords(controller.requireSession().sessionManager.getBranch()),
    line: goalLine(surfaces),
  }));
}
