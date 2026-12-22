// Files the owner attaches on the phone (openspec upload-attachments). They are kept outside every project,
// each in its own private folder, and named in the message by their absolute path here.
import type { FastifyInstance } from 'fastify'
import { createHash, randomBytes } from 'node:crypto'
import { createWriteStream } from 'node:fs'
import { mkdir, rename, rm, statfs } from 'node:fs/promises'
import { homedir } from 'node:os'
import { join } from 'node:path'
import { Transform, type Readable } from 'node:stream'
import { pipeline } from 'node:stream/promises'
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
const idParams = z.object({ id: z.string().regex(/^\d{4}-\d\d-\d\d-[a-f0-9]{12}$/) })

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
    /** An upload whose message was never sent. */
    scope.delete('/api/v1/attachments/:id', async (request, reply) => {
      await rm(join(root, idParams.parse(request.params).id), { recursive: true, force: true })
      return reply.code(204).send()
    })
  })
}
