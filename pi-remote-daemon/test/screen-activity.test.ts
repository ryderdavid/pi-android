import test from 'node:test'
import assert from 'node:assert/strict'
import { ScreenActivity } from '../src/screen-activity.ts'

test('overlap, gaps and unrelated tool ends do not split a turn; idle and disconnect hide it',t=>{
  t.mock.timers.enable({apis:['setTimeout']})
  const seen:(string|null)[]=[]
  const activity=new ScreenActivity(()=>seen.push(activity.current))
  activity.start('a')
  const first=activity.current
  assert.ok(first)
  activity.start('b'); activity.end('a'); activity.end('unrelated')
  t.mock.timers.tick(5000)
  assert.equal(activity.current,first)
  activity.end('b')
  t.mock.timers.tick(2999)
  assert.equal(activity.current,first)
  activity.start('c')
  t.mock.timers.tick(2)
  assert.equal(activity.current,first)
  activity.end('c')
  t.mock.timers.tick(3000)
  assert.equal(seen.at(-1),null)
  activity.start('d')
  assert.equal(activity.current,first)
  activity.end('d'); activity.reset()
  assert.equal(activity.current,null)
  activity.start('e')
  assert.notEqual(activity.current,first)
  const count=seen.length
  t.mock.timers.tick(5000)
  assert.equal(seen.length,count)
  activity.reset()
  assert.equal(activity.current,null)
})
