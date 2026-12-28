import test from 'node:test'
import assert from 'node:assert/strict'
import { mkdirSync, mkdtempSync, rmSync, writeFileSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { piInstall, supported } from '../src/pi-install.ts'

const PACKAGE = 'node_modules/@earendil-works/pi-coding-agent'
function lab(t: { after(fn: () => void): void }) {
  const home = mkdtempSync(join(tmpdir(), 'pi-install-'))
  t.after(() => rmSync(home, { recursive: true, force: true }))
  const put = (dir: string, version: string) => {
    mkdirSync(dir, { recursive: true })
    writeFileSync(join(dir, 'package.json'), JSON.stringify({ version }))
    return dir
  }
  return {
    home, put,
    release: (agentDir: string, version: string) => {
      const dir = put(join(agentDir, 'install/releases', version, PACKAGE), version)
      writeFileSync(join(agentDir, 'install/current-version'), version + '\n')
      return dir
    },
  }
}

test('an update applies to the next chat without a restart', t => {
  const { home, release } = lab(t), agentDir = join(home, '.pi/agent')
  const before = release(agentDir, '1.12.0')
  assert.deepEqual(piInstall({ agentDir }, home), { dir: before, version: '1.12.0' })
  const after = release(agentDir, '1.13.0')
  assert.deepEqual(piInstall({ agentDir }, home), { dir: after, version: '1.13.0' })
})

test('the agent folder comes first, then the usual one', t => {
  const { home, release } = lab(t), agentDir = join(home, 'other')
  const usual = release(join(home, '.pi/agent'), '1.12.0')
  assert.equal(piInstall({ agentDir }, home).dir, usual)
  const own = release(agentDir, '1.11.0')
  assert.equal(piInstall({ agentDir }, home).dir, own)
})

test('a configured folder wins, and is an error when it has no Pi', t => {
  const { home, put, release } = lab(t), agentDir = join(home, '.pi/agent')
  release(agentDir, '1.12.0')
  const piDir = put(join(home, 'elsewhere'), '1.10.0')
  assert.deepEqual(piInstall({ agentDir, piDir }, home), { dir: piDir, version: '1.10.0' })
  assert.throws(() => piInstall({ agentDir, piDir: join(home, 'gone') }, home), /No Pi in .*gone/)
})

test('says where it looked, and refuses a bad name or version', t => {
  const { home, release } = lab(t), agentDir = join(home, '.pi/agent')
  assert.throws(() => piInstall({ agentDir }, home), /not found in .*\.pi\/agent\/install/)
  release(agentDir, '2.0.0')
  assert.throws(() => piInstall({ agentDir }, home), /Pi 2\.0\.0 .*not supported/)
  writeFileSync(join(agentDir, 'install/current-version'), '../../elsewhere\n')
  assert.throws(() => piInstall({ agentDir }, home), /Invalid Pi version/)
})

test('versions from 1.10 to below 2.0', () => {
  for (const v of ['1.10.0', '1.12.0', '1.100.3']) assert.equal(supported(v), true, v)
  for (const v of ['1.9.3', '0.99.0', '2.0.0', '11.0.0', 'nonsense', 'undefined']) assert.equal(supported(v), false, v)
})
