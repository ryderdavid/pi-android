// openspec add-research-tab, on real SDK hosts.
import { test } from 'node:test'
import assert from 'node:assert/strict'
import { mkdir, readFile, writeFile } from 'node:fs/promises'
import { dirname, join } from 'node:path'
import { studio, systemOf } from './studio-harness.ts'
import { WITHOUT_PACKAGES } from '../src/research.ts'
// @ts-expect-error: a plain .mjs module, loaded as-is
import { focusOptions, packageName, withoutPackages } from '../../app/src/main/assets/guest/sdk-host/focus.mjs'

test('a package is known by its name, wherever it comes from', () => {
  for (const [source, name] of [['npm:@hyxi/pi-openspec@2.3.0', '@hyxi/pi-openspec'], ['npm:pi-web-access', 'pi-web-access'], ['npm:pi-goal-loop@0.2.7', 'pi-goal-loop'],
    ['../../Code/pi-studio-extensions/packages/pi-beads', 'pi-beads'], ['/a/packages/pi-jobs/', 'pi-jobs'], ['git:github.com/a/pi-x@v1', 'pi-x']])
    assert.equal(packageName(source), name)
  assert.equal(packageName({ source: 'npm:pi-open-tui', extensions: [] }), 'pi-open-tui')
})

test('the settings of the owner are only seen differently, never written', () => {
  const file = { theme: 'x', packages: ['npm:pi-web-access', '../p/pi-beads'] }
  const own = { getGlobalSettings: () => structuredClone(file), getProjectSettings: () => ({}), getPackages: () => [...file.packages], setPackages: () => assert.fail('written'), setProjectPackages: () => assert.fail('written') }
  const seen = withoutPackages(own, ['pi-beads'])
  assert.deepEqual(seen.getGlobalSettings(), { theme: 'x', packages: ['npm:pi-web-access'] })
  assert.deepEqual(seen.getPackages(), ['npm:pi-web-access'])
  assert.throws(() => seen.setPackages(['npm:pi-web-access']), /coding chat/)
  assert.deepEqual(focusOptions({}, '/a'), {}, 'any other session is as it was')
})

test('a research session leaves the coding work out, and a project keeps it', async t => {
  const s = await studio(t)
  const agent = s.agentDir
  const pack = async (name: string, skill?: string) => {
    const dir = join(agent, 'packs', name); await mkdir(dir, { recursive: true })
    await writeFile(join(dir, 'package.json'), JSON.stringify({ name, version: '1.0.0', type: 'module', pi: { extensions: ['./index.mjs'], ...(skill ? { skills: ['./skills'] } : {}) } }))
    // Leaves a file, so that one that is loaded and then taken out would be noticed.
    await writeFile(join(dir, 'index.mjs'), `import { appendFileSync } from 'node:fs'\nexport default pi => { appendFileSync(${JSON.stringify(join(agent, 'ran'))}, process.cwd() + ' ${name}\\n'); pi.registerCommand('from-${name}', { description: 'x', handler() {} }) }\n`)
    if (skill) { await mkdir(join(dir, 'skills', skill), { recursive: true }); await writeFile(join(dir, 'skills', skill, 'SKILL.md'), `---\nname: ${skill}\ndescription: About ${skill}\n---\nText`) }
    return dir
  }
  const packages = [await pack('pi-beads'), await pack('pi-sign-off', 'sign-off'), await pack('pi-web-access'), await pack('pi-brand-new', 'something-new')]
  for (const skill of ['paseo-advisor', 'wiki-query']) { await mkdir(join(agent, 'skills', skill), { recursive: true }); await writeFile(join(agent, 'skills', skill, 'SKILL.md'), `---\nname: ${skill}\ndescription: About ${skill}\n---\nText`) }
  const file = join(agent, 'settings.json'), settings = JSON.stringify({ ...JSON.parse(await readFile(file, 'utf8')), packages }, null, 1)
  await writeFile(file, settings)
  await writeFile(join(agent, 'AGENTS.md'), 'ALWAYS COMMIT FINISHED WORK'); await writeFile(join(s.scratch, 'AGENTS.md'), 'HE LIKES SHORT ANSWERS')

  const research = await s.open('knowledge'); await research.turn('hello')
  const asked = systemOf(s.requests.at(-1))
  for (const here of ['HE LIKES SHORT ANSWERS', 'wiki-query', 'something-new']) assert.ok(asked.includes(here), here)
  for (const gone of ['ALWAYS COMMIT FINISHED WORK', 'paseo-advisor', 'sign-off</name>']) assert.ok(!asked.includes(gone), gone)
  const project = await s.open('repo:demo'); await project.turn('hello')
  const work = systemOf(s.requests.at(-1))
  for (const here of ['ALWAYS COMMIT FINISHED WORK', 'paseo-advisor', 'wiki-query']) assert.ok(work.includes(here), 'project: ' + here)

  const ran = (await readFile(join(agent, 'ran'), 'utf8')).trim().split('\n').map(l => l.split(' '))
  const of = (cwd: string) => [...new Set(ran.filter(r => r[0] === cwd).map(r => r[1]))].sort()
  assert.deepEqual(of(s.scratch), ['pi-brand-new', 'pi-web-access'], 'the others never ran')
  assert.deepEqual(of(join(s.code, 'demo')), ['pi-beads', 'pi-brand-new', 'pi-sign-off', 'pi-web-access'])
  assert.equal(await readFile(file, 'utf8'), settings, 'his settings are untouched')
})

test('every package on the list exists under that name', async () => {
  // A name that was changed would quietly bring the package back.
  const settings = await readFile(join(process.env.HOME!, '.pi/agent/settings.json'), 'utf8').catch(() => null)
  if (!settings) return
  const there = (JSON.parse(settings).packages ?? []).map(packageName)
  assert.deepEqual(WITHOUT_PACKAGES.filter(p => !there.includes(p)), [])
})
