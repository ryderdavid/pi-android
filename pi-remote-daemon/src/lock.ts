// Short changes to a file that several processes write. Only Node's own modules: the release script uses it too.
import { closeSync, openSync, rmSync, statSync } from 'node:fs'

const LOCK_STALE_MS = 10000
const LOCK_WAIT_MS = 3000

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
