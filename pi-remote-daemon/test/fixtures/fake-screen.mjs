// Stands in for pi-computer's bin/screen.ts. SCREEN_LOG gets one line per command, SCREEN_PORT is its screen server.
import { appendFileSync } from 'node:fs'
import { connect } from 'node:net'
const args = process.argv.slice(2), say = v => console.log(JSON.stringify(v))
appendFileSync(process.env.SCREEN_LOG, args.join(' ') + '\n')
const b64 = s => Buffer.from(s).toString('base64')
if (args[0] === 'status') say({ state: 'running' })
else if (args[0] === 'view') say({ token: 'computer-view-name' })
else if (args[0] === 'page') say({ files: { 'embed.html': b64('<html><head></head><body></body></html>'), 'core/rfb.js': b64('export default 1'), 'secret.txt': b64('no') } })
else if (args[0] === 'pipe') { const s = connect(+process.env.SCREEN_PORT, '127.0.0.1'); process.stdin.pipe(s); s.pipe(process.stdout); s.on('close', () => process.exit()) }
else say({ ok: true })
