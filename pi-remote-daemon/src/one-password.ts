// A key of the owner's from 1Password Connect. It stays in memory: never in a file, a log or an answer to the phone.
import { isAbsolute } from 'node:path'
import { z } from 'zod'
import { readPrivateText } from './agent-config.ts'

const word = z.string().trim().min(1).max(200)
export const origin = (ok: (u: URL) => boolean) => z.string().max(300).refine(s => { const u = URL.parse(s); return !!u && ok(u) && u.origin === s })
export const keyPlace = {
  /** The 1Password Connect server that holds the key, and the 0600 file with its access token. */
  connect: origin(u => u.protocol === 'https:' || u.protocol === 'http:'),
  tokenFile: z.string().max(1024).refine(isAbsolute),
  /** By name or by id. */
  vault: word, item: word, field: word,
}
export type KeyPlace = { connect: string, tokenFile: string, vault: string, item: string, field: string }
/** `key`: the password manager does not have it, or does not accept this Mac. */
export class NoKey extends Error {
  readonly reason: 'key' | 'unreachable'
  constructor(reason: 'key' | 'unreachable') { super('no key: ' + reason); this.reason = reason }
}

/** Reads the key from 1Password Connect: vault, item and field, each by name or id. */
export async function fetchKey(own: KeyPlace): Promise<string> {
  let token
  try { token = readPrivateText(own.tokenFile)?.trim() } catch { /* not the owner's alone */ }
  if (!token) throw new NoKey('key')
  const get = async (path: string): Promise<any> => {
    let answer
    try { answer = await fetch(own.connect + '/v1/vaults' + path, { redirect: 'error', signal: AbortSignal.timeout(10_000), headers: { authorization: 'Bearer ' + token } }) }
    catch { throw new NoKey('unreachable') }
    if (!answer.ok) throw new NoKey(answer.status < 500 ? 'key' : 'unreachable')
    return answer.json().catch(() => { throw new NoKey('unreachable') })
  }
  const pick = (list: any, wanted: string, name: string) => {
    const found = Array.isArray(list) ? list.find(e => e?.id === wanted) ?? list.find(e => e?.[name] === wanted) : null
    if (!found) throw new NoKey('key')
    return found
  }
  const vault = encodeURIComponent(pick(await get(''), own.vault, 'name').id)
  const item = encodeURIComponent(pick(await get(`/${vault}/items`), own.item, 'title').id)
  const value = pick((await get(`/${vault}/items/${item}`)).fields, own.field, 'label').value
  // Anything else could not be sent as a header.
  if (typeof value !== 'string' || !/^[\x21-\x7e]{8,500}$/.test(value.trim())) throw new NoKey('key')
  return value.trim()
}
