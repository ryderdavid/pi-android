// Stands in for /bin/launchctl in the rollout fixture test: bootstrap starts the plist's program,
// list prints running jobs, bootout stops one. State lives in PI_FAKE_LAUNCHD (a JSON file).
import {execFileSync, spawn} from 'node:child_process'
import {existsSync, openSync, readFileSync, writeFileSync} from 'node:fs'

const state = process.env.PI_FAKE_LAUNCHD!
const jobs: Record<string, number> = existsSync(state) ? JSON.parse(readFileSync(state, 'utf8')) : {}
const save = () => writeFileSync(state, JSON.stringify(jobs))
const alive = (pid: number) => { try { process.kill(pid, 0); return true } catch { return false } }
const [cmd, , arg] = process.argv.slice(2)
if (cmd === 'list') {
  console.log('PID\tStatus\tLabel')
  for (const [label, pid] of Object.entries(jobs)) if (alive(pid)) console.log(`${pid}\t0\t${label}`)
} else if (cmd === 'bootstrap') {
  const job = JSON.parse(execFileSync('/usr/bin/plutil', ['-convert', 'json', '-o', '-', arg], {encoding: 'utf8'}))
  const [program, ...args] = job.ProgramArguments
  const child = spawn(program, args, {cwd: job.WorkingDirectory, detached: true,
    env: {...process.env, ...job.EnvironmentVariables},
    stdio: ['ignore', openSync(job.StandardOutPath, 'a'), openSync(job.StandardErrorPath, 'a')]})
  child.unref()
  jobs[job.Label] = child.pid!
  save()
} else if (cmd === 'bootout') {
  const label = process.argv[3].split('/').pop()!
  if (jobs[label] && alive(jobs[label])) process.kill(jobs[label], 'SIGTERM')
  delete jobs[label]
  save()
} else process.exit(64)
