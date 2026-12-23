// Move this Mac's older chats into Pi's standard project folders (openspec standard-session-storage).
//
//   node scripts/session-storage.ts [preview]
//   node scripts/session-storage.ts apply
//   node scripts/session-storage.ts undo
//
// The running daemon does the work, because it knows which chats are open. Prints folders and counts, never chat
// content. Close any desktop Pi started with --session-dir first: the daemon cannot see it.
import {basename, dirname} from 'node:path'
import {loadConfig} from '../src/config.ts'
import type {StorageReport} from '../src/session-storage.ts'

const action = process.argv[2] ?? 'preview'
if (!['preview', 'apply', 'undo'].includes(action)) { console.error('usage: session-storage.ts [preview | apply | undo]'); process.exit(1) }
const config = loadConfig()
const response = await fetch(`http://127.0.0.1:${config.port}/api/v1/control/session-storage`, {
  method: 'POST', headers: {authorization: 'Bearer ' + config.bearerToken, 'content-type': 'application/json'},
  body: JSON.stringify(action === 'preview' ? {action} : {action, confirmed: true}),
})
if (!response.ok) { console.error(`The daemon refused (${response.status}).`); process.exit(1) }
const report = await response.json() as StorageReport
const count = <T>(items: T[], key: (item: T) => string) => [...items.reduce((m, i) => m.set(key(i), (m.get(key(i)) ?? 0) + 1), new Map<string, number>())].sort()
console.log(`${action === 'preview' ? 'Would move' : 'Moved'} ${report.moves.length} chats`)
for (const [to, n] of count(report.moves, m => `${basename(dirname(m.from))} -> ${basename(dirname(m.to))}`)) console.log(`  ${String(n).padStart(3)}  ${to}`)
console.log(`${action === 'preview' ? 'Would update' : 'Updated'} the parent path in ${report.parents.length} chats`)
console.log(`Skipped ${report.skipped.length}`)
for (const s of report.skipped) console.log(`  ${s.reason.padEnd(14)} ${basename(s.file)}`)
if (report.backup) console.log(`Backup: ${report.backup}`)
