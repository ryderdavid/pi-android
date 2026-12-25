// Rollout decisions (openspec migrate-sessions-on-daemon-rollout D5–D7). Pure functions; the
// commands that act on launchd, Tailscale and the config live in scripts/rollout.ts.

/** One running daemon on this Mac, as the rollout sees it. */
export type Daemon = {
  label: string
  pid: number
  port: number
  /** From `/api/v1/health`. */
  sessions: number
  /** Has `GET /api/v1/sessions` and the handover routes. Older releases do not. */
  handover: boolean
  /** Established TCP connections to its port: clients or a newer daemon relaying to it. */
  connections: number
}

export const LOGIN_AGENT = 'com.pi.remote-daemon'

/**
 * Which daemons can stop now. Daemons relay to the one before them, oldest at the lowest port,
 * so only a run at the old end can go. A daemon with handover is safe to stop once its sessions
 * have moved off and nothing is connected. A daemon from before handover can never give its
 * sessions up; with [legacyApproved] it stops when nothing is connected, ending its idle sessions
 * (their conversations stay on disk and reopen in a fresh process). The login agent's job is
 * never stopped: it ends at logout and restarts from the current release.
 */
export function retirable(daemons: Daemon[], currentPort: number, legacyApproved: boolean): Daemon[] {
  const older = daemons.filter(d => d.port !== currentPort).sort((a, b) => a.port - b.port)
  const out: Daemon[] = []
  for (const d of older) {
    // A daemon with handover reports its sessions itself; its connections include the newer
    // daemon polling it, so they say nothing. An older daemon is judged by its connections.
    if (d.handover ? d.sessions !== 0 : !legacyApproved || d.connections > 0) break
    if (d.label !== LOGIN_AGENT) out.push(d)
  }
  return out
}

/** `scripts/idea-lab.ts` listens here on and off while a test phone is in use. */
export const LAB_PORT = 4199

/** Ports in the output of `lsof -nP -iTCP -sTCP:LISTEN -Fn`, whoever holds them. */
export const listeningPorts = (lsof: string): number[] =>
  [...new Set(lsof.split('\n').flatMap(l => /^n.*:(\d+)$/.exec(l)?.[1] ?? []).map(Number))]

/** The next temporary job number and port after the ones in use. */
export function nextRoll(labels: string[], currentPort: number, used: number[]) {
  const n = Math.max(0, ...labels.map(l => Number(/\.roll(\d+)$/.exec(l)?.[1] ?? 0))) + 1
  let port = currentPort + 1
  while (used.includes(port) || port === LAB_PORT) port++
  return {label: `${LOGIN_AGENT}.roll${n}`, n, port}
}

/**
 * The daemon's own process for a launchd job, from `ps -Ao pid=,ppid=,command=`. Behind Studio Launcher
 * launchd reports the launcher, and the daemon that owns the port is its child (openspec
 * start-daemons-through-launcher D2).
 */
export function daemonPid(jobPid: number, ps: string): number {
  const rows = ps.split('\n').flatMap(l => { const m = /^\s*(\d+)\s+(\d+)\s+(.*)$/.exec(l); return m ? [{pid: +m[1], ppid: +m[2], command: m[3]}] : [] })
  if (!rows.find(r => r.pid === jobPid)?.command.includes('/studio-launcher ')) return jobPid
  return rows.find(r => r.ppid === jobPid)?.pid ?? jobPid
}

const esc = (v: string) => v.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;')

/** The launchd job for a rolling daemon: the release's rolling.ts, linked to the previous daemon, started
 *  by Studio Launcher when [launcher] is given so that macOS asks for file access once, for the launcher. */
export function rollingPlist(o: {label: string, node: string, release: string, previousPid: number, previousPort: number,
  logDir: string, n: number, env: Record<string, string>, launcher?: string}) {
  const dir = `${o.release}/pi-remote-daemon`
  const str = (k: string, v: string) => `\t<key>${k}</key>\n\t<string>${esc(v)}</string>\n`
  const env = Object.entries(o.env).map(([k, v]) => `\t\t<key>${esc(k)}</key>\n\t\t<string>${esc(v)}</string>\n`).join('')
  return `<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0">
<dict>
\t<key>EnvironmentVariables</key>
\t<dict>
${env}\t</dict>
\t<key>KeepAlive</key>
\t<true/>
${str('Label', o.label)}\t<key>ProgramArguments</key>
\t<array>
${(o.launcher ? [o.launcher, o.label, '--'] : []).map(a => `\t\t<string>${esc(a)}</string>\n`).join('')}\t\t<string>${esc(o.node)}</string>
\t\t<string>${esc(dir + '/scripts/rolling.ts')}</string>
\t\t<string>${o.previousPid}</string>
\t\t<string>${o.previousPort}</string>
\t</array>
\t<key>RunAtLoad</key>
\t<true/>
${str('StandardErrorPath', `${o.logDir}/roll${o.n}.err.log`)}${str('StandardOutPath', `${o.logDir}/roll${o.n}.out.log`)}\t<key>ThrottleInterval</key>
\t<integer>15</integer>
\t<key>Umask</key>
\t<integer>63</integer>
${str('WorkingDirectory', dir)}</dict>
</plist>
`
}
