// Files the owner attaches on the phone (openspec upload-attachments). They are kept outside every project,
// each in its own private folder, and named in the message by their absolute path here.
import type { FastifyInstance } from 'fastify'
import { execFile } from 'node:child_process'
import { createHash, randomBytes } from 'node:crypto'
import { createWriteStream } from 'node:fs'
import { lstat, mkdir, open, readFile, readdir, rename, rm, statfs } from 'node:fs/promises'
import { homedir } from 'node:os'
import { basename, dirname, join } from 'node:path'
import { Transform, type Readable } from 'node:stream'
import { pipeline } from 'node:stream/promises'
import { promisify } from 'node:util'
import { z } from 'zod'
import type { Config } from './config.ts'

/** Never fill the Mac's disk: this much stays free. */
const KEEP_FREE = 1024 ** 3
const MAX_NAME_BYTES = 180
const refuse = (statusCode: number) => Object.assign(new Error('Request rejected'), { statusCode })

export const attachmentsRoot = (config: Config) => config.attachmentsRoot ?? join(homedir(), '.pi/attachments')

/** A plain file name: no path, no control characters, not hidden, and short enough for the file system. */
export function attachmentName(raw: string): string {
  let name = raw.normalize('NFC').split(/[/\\]/).at(-1)!
    .replace(/[\p{Cc}\p{Cf}\p{Zl}\p{Zp}\p{Cs}:*?"<>|]/gu, '_').trim().replace(/^[.\s]+/, '').trim()
  if (!name) name = 'attachment'
  const dot = name.lastIndexOf('.')
  const extension = dot > 0 && Buffer.byteLength(name.slice(dot)) <= 20 ? name.slice(dot) : ''
  let stem = extension ? name.slice(0, dot) : name
  while (Buffer.byteLength(stem + extension) > MAX_NAME_BYTES) stem = [...stem].slice(0, -1).join('')
  return stem + extension
}

const uploadQuery = z.object({ name: z.string().min(1).max(1024) })
/** Names one upload. It is also the name of its folder. */
export const attachmentId = z.string().regex(/^\d{4}-\d\d-\d\d-[a-f0-9]{12}$/)
const idParams = z.object({ id: attachmentId })

export type Attachment = { id: string, name: string, path: string, size: number }
/** The upload with this id, or null when it is gone. */
export async function findAttachment(root: string, id: string): Promise<Attachment | null> {
  const dir = join(root, attachmentId.parse(id))
  const name = (await readdir(dir).catch(() => [] as string[])).find(n => !n.startsWith('.'))
  const stat = name ? await lstat(join(dir, name)).catch(() => null) : null
  return name && stat?.isFile() ? { id, name, path: join(dir, name), size: stat.size } : null
}

// How a message for the assistant names its files (openspec assistant-attachments D2). pi-computer reads the paths.
const OPEN = '<attachments>', CLOSE = '</attachments>'
const BLOCK = /(?:^|\n\n)<attachments>\n((?:- \/[^\n]+\n)+)<\/attachments>/
const amount = (bytes: number) => bytes >= 1024 ** 3 ? (bytes / 1024 ** 3).toFixed(1) + ' GB' : bytes >= 1024 ** 2 ? (bytes / 1024 ** 2).toFixed(1) + ' MB' : bytes >= 1024 ? Math.floor(bytes / 1024) + ' KB' : bytes + ' B'
export const nameFiles = (text: string, files: Attachment[]) => files.length
  ? [text.trim(), [OPEN, ...files.map(f => `- ${f.path} (${amount(f.size)})`), CLOSE].join('\n')].filter(Boolean).join('\n\n') : text
/** The message without what Pi adds behind the files, such as how far it shrank a picture. */
export function asSent(text: string) {
  const found = BLOCK.exec(text)
  return (found ? text.slice(0, found.index + found[0].length) : text).trim()
}
export function readFiles(text: string): { text: string, files: { id: string, name: string, size: string, image: boolean }[] } {
  const found = BLOCK.exec(text)
  if (!found) return { text, files: [] }
  const files = found[1].trim().split('\n').flatMap(line => {
    const m = /^- (\/.+) \(([\d.]+ (?:B|KB|MB|GB))\)$/.exec(line), id = m && basename(dirname(m[1]))
    return m && attachmentId.safeParse(id).success ? [{ id: id!, name: basename(m[1]), size: m[2], image: /\.(png|jpe?g|gif|webp|heic|heif|bmp)$/i.test(m[1]) }] : []
  })
  return files.length ? { text: text.slice(0, found.index).trim(), files } : { text, files }
}

const PREVIEW = '.preview.jpg', PREVIEW_PX = '1600', SMALL = 8 * 1024 ** 2
/** What the first bytes say, whatever the name is. */
async function pictureType(path: string) {
  const handle = await open(path)
  try {
    const { buffer, bytesRead } = await handle.read(Buffer.alloc(12), 0, 12, 0), b = buffer.subarray(0, bytesRead), s = b.toString('latin1')
    return s.startsWith('\x89PNG') ? 'image/png' : s.startsWith('\xff\xd8\xff') ? 'image/jpeg' : s.startsWith('GIF8') ? 'image/gif' : s.startsWith('RIFF') && s.slice(8) === 'WEBP' ? 'image/webp' : /^ftyp(hei|hev|mif|msf|avif)/.test(s.slice(4)) ? 'image/heic' : null
  } finally { await handle.close() }
}
/** A small JPEG of a picture, made once and kept beside it. Without `sips` a small original does. */
async function preview(file: Attachment): Promise<{ type: string, bytes: Buffer } | null> {
  const type = await pictureType(file.path)
  if (!type) return null
  const made = join(dirname(file.path), PREVIEW)
  const kept = await readFile(made).catch(() => null)
  if (kept) return { type: 'image/jpeg', bytes: kept }
  const temp = join(dirname(file.path), '.' + randomBytes(6).toString('hex') + '.jpg')
  try {
    await promisify(execFile)('/usr/bin/sips', ['-s', 'format', 'jpeg', '-Z', PREVIEW_PX, file.path, '--out', temp], { timeout: 20_000 })
    const bytes = await readFile(temp)
    await rename(temp, made)
    return { type: 'image/jpeg', bytes }
  } catch {
    await rm(temp, { force: true })
    return file.size <= SMALL && type !== 'image/heic' ? { type, bytes: await readFile(file.path) } : null
  }
}

export function registerAttachments(app: FastifyInstance, config: Config) {
  const root = attachmentsRoot(config)
  // Its own scope, so raw bodies are accepted here and nowhere else. The token check still applies.
  void app.register(async scope => {
    scope.addContentTypeParser('application/octet-stream', { bodyLimit: Number.MAX_SAFE_INTEGER }, (_request: unknown, body: Readable, done: (error: null, body: Readable) => void) => done(null, body))
    scope.post('/api/v1/attachments', { bodyLimit: Number.MAX_SAFE_INTEGER }, async request => {
      const name = attachmentName(uploadQuery.parse(request.query).name)
      const body = request.body as Readable | undefined
      if (!body || typeof body.pipe !== 'function') throw refuse(415)
      const declared = Number(request.headers['content-length'] ?? 0)
      if (declared > config.maxAttachmentBytes) throw refuse(413)
      await mkdir(root, { recursive: true, mode: 0o700 })
      const disk = await statfs(root)
      const room = Math.min(config.maxAttachmentBytes, disk.bavail * disk.bsize - KEEP_FREE)
      if (declared > room || room <= 0) throw refuse(507)
      const id = new Date().toISOString().slice(0, 10) + '-' + randomBytes(6).toString('hex')
      const dir = join(root, id)
      await mkdir(dir, { mode: 0o700 })
      const partial = join(dir, '.partial')
      const hash = createHash('sha256')
      let size = 0
      try {
        await pipeline(body, new Transform({
          transform(chunk: Buffer, _encoding, next) {
            size += chunk.length
            if (size > room) return next(refuse(room === config.maxAttachmentBytes ? 413 : 507))
            hash.update(chunk)
            next(null, chunk)
          },
        }), createWriteStream(partial, { flags: 'wx', mode: 0o600 }))
        await rename(partial, join(dir, name))
      } catch (error: any) {
        await rm(dir, { recursive: true, force: true })
        throw error?.code === 'ENOSPC' ? refuse(507) : error
      }
      return { id, path: join(dir, name), name, size, sha256: hash.digest('hex') }
    })
    /** A picture as the conversation shows it (openspec assistant-attachments D5). */
    scope.get('/api/v1/attachments/:id/preview', async (request, reply) => {
      const file = await findAttachment(root, idParams.parse(request.params).id)
      const picture = file && await preview(file)
      if (!picture) return reply.code(404).send({ error: 'no_preview' })
      return reply.type(picture.type).send(picture.bytes)
    })
    /** An upload whose message was never sent. */
    scope.delete('/api/v1/attachments/:id', async (request, reply) => {
      await rm(join(root, idParams.parse(request.params).id), { recursive: true, force: true })
      return reply.code(204).send()
    })
  })
}
