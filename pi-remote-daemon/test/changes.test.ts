import { test } from 'node:test'
import assert from 'node:assert/strict'
import { execFile } from 'node:child_process'
import { randomBytes } from 'node:crypto'
import { mkdtemp, mkdir, writeFile, rm } from 'node:fs/promises'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { promisify } from 'node:util'
import { schema } from '../src/config.ts'
import { buildServer } from '../src/server.ts'

test('authenticated changes preserve the branch, difficult filenames and exact Git diff', async t => {
  const root = await mkdtemp(join(tmpdir(), 'pi-git-'))
  t.after(() => rm(root, {recursive:true, force:true}))
  const cwd = join(root, 'sample')
  await mkdir(cwd)
  const git = (...args: string[]) => promisify(execFile)('/usr/bin/git', [
    '-c', 'user.name=Pi Test', '-c', 'user.email=test@example.invalid',
    '-c', 'commit.gpgsign=false', '-c', 'core.hooksPath=/dev/null', ...args
  ], {cwd, env:{PATH:'/usr/bin:/bin', HOME:root, GIT_CONFIG_NOSYSTEM:'1'}})
  await git('init', '-q', '-b', 'test/diff')
  await writeFile(join(cwd, 'two words.txt'), 'BLUE\n')
  await git('add', '--', 'two words.txt')
  await git('commit', '-qm', 'baseline')
  await writeFile(join(cwd, 'two words.txt'), 'GREEN\n')
  await writeFile(join(cwd, 'new\nfile.txt'), 'untracked\n')
  const config = schema.parse({codeRoot:root, bearerToken:randomBytes(32).toString('hex')})
  const app = await buildServer(config)
  t.after(async () => { await app.close() })
  const branchUrl = '/api/v1/workspaces/repo%3Asample/branch'
  const headers = {authorization:'Bearer ' + config.bearerToken}
  assert.equal((await app.inject({url:branchUrl})).statusCode, 401)
  const readBranch = async () => (await app.inject({url:branchUrl, headers})).json()
  assert.deepEqual(await readBranch(), {branch:'test/diff'})
  await git('switch', '--detach')
  assert.deepEqual(await readBranch(), {branch:''})
  await git('switch', 'test/diff')
  const url = '/api/v1/workspaces/repo%3Asample/changes'
  assert.equal((await app.inject({url})).statusCode, 401)
  const response = await app.inject({url, headers:{authorization:'Bearer ' + config.bearerToken}})
  assert.equal(response.statusCode, 200)
  const {branch, files, diff} = response.json()
  assert.equal(branch, 'test/diff')
  assert.deepEqual(files, [
    {file:'two words.txt', status:' M'},
    {file:'new\nfile.txt', status:'??'}
  ])
  assert.equal(diff, (await git('diff', '--no-color', 'HEAD', '--')).stdout)
  assert.match(diff, /-BLUE\n\+GREEN/)
})
