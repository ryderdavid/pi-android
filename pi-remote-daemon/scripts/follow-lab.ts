// A throwaway daemon and a second Pi, for seeing a followed chat in the app (openspec follow-other-copy 1.4).
//   PI_TURN_LOCK=<package> node scripts/follow-lab.ts [port]     prints {endpoint, token}
// Once a chat in `demo` has a finished reply, "desktop Pi" opens it and writes in it. Pair with workspace repo:demo, through
// `adb reverse`, then run FollowOtherCopyLiveTest. Nothing of the owner's is used. Ctrl-C ends it.
import { spawn } from 'node:child_process'
import { readFileSync } from 'node:fs'
import { readdir, readFile, writeFile } from 'node:fs/promises'
import { homedir } from 'node:os'
import { join } from 'node:path'
import { setTimeout as delay } from 'node:timers/promises'
import { piInstall } from '../src/pi-install.ts'
import { studio } from '../test/studio-harness.ts'

const ends: (() => unknown)[] = []
const s = await studio({ after: f => ends.push(f) }, { config: { port: Number(process.argv[2] ?? 4199) } })
const settings = join(s.agentDir, 'settings.json')
const lock = process.env.PI_TURN_LOCK ?? join(homedir(), 'Code/pi-studio-extensions/packages/pi-turn-lock')
await writeFile(settings, JSON.stringify({ ...JSON.parse(await readFile(settings, 'utf8')), extensions: [join(lock, 'extensions/index.ts')] }))
s.scripts(request => JSON.stringify(request.messages.at(-1)).includes('from the desk')
  ? { text: 'Written on the computer.', slowMs: 12000, tool: { name: 'bash', args: { command: 'echo desk-output; sleep 4' } } } : null)
console.log(JSON.stringify({ endpoint: s.base, token: s.config.bearerToken }))

const { dir } = piInstall(s.config)
const cli = join(dir, JSON.parse(readFileSync(join(dir, 'package.json'), 'utf8')).bin.pi)
const seen = new Set<string>()
process.on('SIGINT', async () => { for (const end of ends.reverse()) await end(); process.exit() })
for (;;) {
  await delay(500)
  for (const f of await readdir(join(s.agentDir, 'sessions'), { recursive: true }).catch(() => [])) {
    const file = join(s.agentDir, 'sessions', f)
    if (!f.endsWith('.jsonl') || seen.has(f) || !(await readFile(file, 'utf8')).includes('"text":"done"')) continue
    seen.add(f)
    await delay(3000)
    console.log('desktop Pi writes in', f)
    const env = Object.fromEntries(Object.entries(process.env).filter(([k]) => !k.startsWith('PI_')))
    const desktop = spawn(process.execPath, [cli, '--mode', 'rpc', '--session', file], { cwd: join(s.code, 'demo'),
      env: { ...env, PI_CODING_AGENT_DIR: s.agentDir, PI_OFFLINE: '1', PI_SKIP_VERSION_CHECK: '1' }, stdio: ['pipe', 'ignore', 'inherit'] })
    ends.push(() => desktop.kill())
    desktop.stdin.write(JSON.stringify({ id: 'x', type: 'prompt', message: 'from the desk' }) + '\n')
  }
}
