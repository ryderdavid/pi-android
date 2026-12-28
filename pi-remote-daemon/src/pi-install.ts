// Which Pi the daemon runs (openspec follow-native-pi-install).
import { readFileSync } from 'node:fs'
import { homedir } from 'node:os'
import { join } from 'node:path'

const PACKAGE = 'node_modules/@earendil-works/pi-coding-agent'
export interface PiInstall { dir: string, version: string }

const read = (file: string) => { try { return readFileSync(file, 'utf8') } catch { return undefined } }

/** 1.10 is what the host was written for. A new major version may change the SDK. */
export function supported(version: string) {
  const [, major, minor] = /^(\d+)\.(\d+)\.\d+/.exec(version) ?? []
  return Number(major) === 1 && Number(minor) >= 10
}

/** The release the native installer marks as current. `roots`: its folders, first match wins. */
function nativeDir(roots: string[]) {
  for (const root of roots) {
    const current = read(join(root, 'current-version'))?.split('\n')[0]
    if (current === undefined) continue
    // The same rule as the installer's own `pi` command.
    if (!/^[0-9A-Za-z._+-]+$/.test(current) || current === '.' || current === '..')
      throw Error(`Invalid Pi version in ${join(root, 'current-version')}`)
    return join(root, 'releases', current, PACKAGE)
  }
  throw Error(`Pi's native installation was not found in ${roots.join(' or ')}`)
}

/** Ask at each use: `pi update` changes the answer while the daemon runs. */
export function piInstall(config: { piDir?: string, agentDir: string }, home = homedir()): PiInstall {
  const dir = config.piDir ?? nativeDir([...new Set([join(config.agentDir, 'install'), join(home, '.pi/agent/install')])])
  const manifest = read(join(dir, 'package.json'))
  if (manifest === undefined) throw Error(`No Pi in ${dir}`)
  const version = String(JSON.parse(manifest).version)
  if (!supported(version)) throw Error(`Pi ${version} in ${dir} is not supported: expected 1.10 or newer, below 2.0`)
  return { dir, version }
}
