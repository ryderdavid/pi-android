// The Mac's record of archived and pinned chats (openspec archive-on-mac D1 to D5).
//
// One JSON file in the agent directory. The daemon, an older daemon still draining sessions, and
// session hosts can all write it, so every change is a short synchronous read-change-rename under a
// lock file. Chat files are never touched.
import { randomUUID } from 'node:crypto'
import { closeSync, mkdirSync, openSync, readFileSync, renameSync, rmSync, statSync, writeFileSync } from 'node:fs'
import { join } from 'node:path'
import { z } from 'zod'

export const UNDO_MS = 10000
const MAX_PINS = 24
const MAX_APPLIED = 1000
const LOCK_STALE_MS = 10000
const LOCK_WAIT_MS = 3000

const sessionId = z.string().regex(/^[A-Za-z0-9_-]{1,128}$/)
const folder = z.string().min(1).max(4096).refine(s => s.startsWith('/') && !s.includes('\0'))
const at = z.number().int().safe().nonnegative()
const policy = z.object({ days: z.union([z.literal(0), z.literal(7), z.literal(14), z.literal(30), z.literal(90)]), keepNamed: z.boolean() })
const op = z.string().min(1).max(200)

export const libraryOp = z.discriminatedUnion('kind', [
  // delayMs, not a time: the Mac's clock decides, so a phone with a wrong clock cannot misfile a chat.
  z.object({ op, kind: z.literal('archive'), id: sessionId, delayMs: z.number().int().min(0).max(60000).optional() }).strict(),
  z.object({ op, kind: z.literal('unarchive'), id: sessionId }).strict(),
  z.object({ op, kind: z.literal('archiveProject'), cwd: folder }).strict(),
  z.object({ op, kind: z.literal('unarchiveProject'), cwd: folder }).strict(),
  z.object({ op, kind: z.literal('pin'), id: sessionId }).strict(),
  z.object({ op, kind: z.literal('unpin'), id: sessionId }).strict(),
  // onlyIfUnset: the one-time copy from the phone never replaces a policy the Mac already has.
  z.object({ op, kind: z.literal('policy'), ...policy.shape, onlyIfUnset: z.boolean().optional() }).strict(),
])
export type LibraryOp = z.infer<typeof libraryOp>

const stateSchema = z.object({
  v: z.literal(1),
  revision: z.number().int().nonnegative(),
  sessions: z.record(z.string(), z.object({ at })),
  projects: z.record(z.string(), z.object({ at })),
  pins: z.array(z.string()),
  policy: policy.nullable(),
  applied: z.array(z.string()),
})
export type LibraryState = z.infer<typeof stateSchema>

const empty = (): LibraryState => ({ v: 1, revision: 0, sessions: {}, projects: {}, pins: [], policy: null, applied: [] })
export const libraryFile = (agentDir: string) => join(agentDir, 'studio-library.json')

/** The record exists but cannot be used. It is left in place for the owner, never overwritten. */
export class LibraryDamaged extends Error {}

export function readLibrary(agentDir: string): LibraryState {
  let raw: string
  try { raw = readFileSync(libraryFile(agentDir), 'utf8') } catch (error: any) {
    if (error.code === 'ENOENT') return empty()
    throw error
  }
  try { return stateSchema.parse(JSON.parse(raw)) } catch { throw new LibraryDamaged('studio-library.json cannot be read') }
}

const sleep = (ms: number) => Atomics.wait(new Int32Array(new SharedArrayBuffer(4)), 0, 0, ms)

/** Runs [work] while holding [file]'s lock. For short synchronous changes only. */
export function locked<T>(file: string, work: () => T): T {
  const lock = file + '.lock'
  const deadline = Date.now() + LOCK_WAIT_MS
  for (;;) {
    try { closeSync(openSync(lock, 'wx', 0o600)); break } catch (error: any) {
      if (error.code !== 'EEXIST') throw error
    }
    try {
      // The work under the lock takes milliseconds: an old lock belongs to a process that died.
      if (Date.now() - statSync(lock).mtimeMs > LOCK_STALE_MS) { rmSync(lock, { force: true }); continue }
    } catch (error: any) { if (error.code === 'ENOENT') continue; throw error }
    if (Date.now() > deadline) throw Error(file + ' is busy')
    sleep(5)
  }
  try { return work() } finally { rmSync(lock, { force: true }) }
}

function apply(state: LibraryState, change: LibraryOp, now: number) {
  switch (change.kind) {
    case 'archive': state.sessions[change.id] = { at: now + (change.delayMs ?? 0) }; break
    case 'unarchive': delete state.sessions[change.id]; break
    case 'archiveProject': state.projects[change.cwd] = { at: now }; break
    case 'unarchiveProject': delete state.projects[change.cwd]; break
    case 'pin': if (!state.pins.includes(change.id)) state.pins = [change.id, ...state.pins].slice(0, MAX_PINS); break
    case 'unpin': state.pins = state.pins.filter(id => id !== change.id); break
    case 'policy':
      if (!change.onlyIfUnset || !state.policy) state.policy = { days: change.days, keepNamed: change.keepNamed }
  }
}

/** Applies [ops] in order, skipping any already applied, and returns the resulting record. */
export function changeLibrary(agentDir: string, ops: readonly LibraryOp[], now = Date.now()): LibraryState {
  mkdirSync(agentDir, { recursive: true, mode: 0o700 })
  return locked(libraryFile(agentDir), () => {
    const state = readLibrary(agentDir)
    const seen = new Set(state.applied)
    const fresh = ops.filter(o => !seen.has(o.op) && seen.add(o.op))
    if (!fresh.length) return state
    for (const change of fresh) apply(state, change, now)
    state.applied = [...state.applied, ...fresh.map(o => o.op)].slice(-MAX_APPLIED)
    state.revision++
    const temp = libraryFile(agentDir) + '.' + randomUUID()
    try {
      writeFileSync(temp, JSON.stringify(state), { flag: 'wx', mode: 0o600 })
      renameSync(temp, libraryFile(agentDir))
    } catch (error) { rmSync(temp, { force: true }); throw error }
    return state
  })
}

/** What clients see: no bookkeeping, and the Mac's clock so a pending time can be judged. */
export function libraryView(state: LibraryState, now = Date.now()) {
  const { applied: _applied, v: _v, ...view } = state
  return { ...view, now }
}
