// The device link between the hub and a phone (docs/04-data-and-sync.md > The link protocol), version 1.
// One JSON object per WebSocket text frame, each with `t`. The phone app reads the same examples
// (protocol/examples/link) in its own tests, so the two sides cannot drift apart.
// Kept out of index.ts: it uses node:crypto, and the dashboard never needs it.

import { createHash } from 'node:crypto'
import { z } from 'zod'
import { EVENT_TYPES, MAX_BODY, MAX_TITLE, MAX_WHO } from './events.ts'
import { isScope } from './scopes.ts'
import { WORDS } from './words.ts'

export const LINK_VERSION = 1
export const MAX_BATCH = 200
export const LINK_PORT = 47800

const id = z.string().min(1).max(100)
const time = z.number().int().nonnegative()
const seq = z.number().int().positive()
const scopeKey = z.string().refine(isScope, 'not a scope')
const grantState = z.enum(['off', 'ask', 'on'])
const collect = z.partialRecord(scopeKey, z.boolean())

export const linkEvent = z.object({
  seq,
  type: z.enum(EVENT_TYPES),
  occurredAt: time,
  who: z.string().max(MAX_WHO).optional(),
  whoKey: z.string().max(MAX_WHO).optional(),
  app: z.string().max(200).optional(),
  title: z.string().max(MAX_TITLE).optional(),
  body: z.string().max(MAX_BODY).optional(),
  data: z.record(z.string(), z.unknown()).optional(),
})

const hello = z.object({ t: z.literal('hello'), v: z.literal(LINK_VERSION), deviceId: id, token: z.string().min(1).max(200), appVersion: z.string().max(40), lastSeq: z.number().int().nonnegative(), time })
const welcome = z.object({ t: z.literal('welcome'), v: z.literal(LINK_VERSION), ackSeq: z.number().int().nonnegative(), time, collect, settingsRev: z.number().int().nonnegative() })
// Why a hub refused: not paired (or token not known), too many wrong tries, or a frame it could not read.
// `code` is absent from older hubs, and a refusal without it means 'not-paired'.
export const REFUSED_CODES = ['not-paired', 'locked-out', 'bad-frame'] as const
// What the phone still needs before a collect switch that is on can do anything, first missing thing first.
export const NEEDS = ['permission', 'notification-access', 'apps'] as const
const refused = z.object({ t: z.literal('refused'), reason: z.string().min(1).max(300), code: z.enum(REFUSED_CODES).optional() })
const hex64 = z.string().regex(/^[0-9a-f]{64}$/)
const nonce = z.string().min(16).max(100)
// Pairing is a commit-then-reveal exchange: the phone commits to its random value, the hub answers with its own,
// then the phone reveals. The words come from both, so a device in between cannot steer them (docs/04, step 4).
const pair = z.object({
  t: z.literal('pair'),
  v: z.literal(LINK_VERSION),
  code: z.string().min(1).max(100),
  commit: hex64,
  deviceName: z.string().trim().min(1).max(60),
  model: z.string().max(100),
  appVersion: z.string().max(40),
})
const pairNonce = z.object({ t: z.literal('pair-nonce'), nonce })
const pairReveal = z.object({ t: z.literal('pair-reveal'), nonce })
const paired = z.object({ t: z.literal('paired'), deviceId: id, token: z.string().min(1).max(200), hubName: z.string().max(60) })
const events = z
  .object({ t: z.literal('events'), from: seq, items: z.array(linkEvent).min(1).max(MAX_BATCH) })
  .refine(f => f.items.every((e, i) => e.seq === f.from + i), 'items must be numbered from `from`, one after another')
const ack = z.object({ t: z.literal('ack'), seq: z.number().int().nonnegative() })
const gap = z.object({ t: z.literal('gap'), from: seq, to: seq, reason: z.string().max(200) }).refine(f => f.to >= f.from, '`to` before `from`')
const cmd = z.object({
  t: z.literal('cmd'),
  id,
  name: z.string().min(1).max(60),
  args: z.record(z.string(), z.unknown()),
  origin: z.enum(['person', 'agent']),
  approved: z.boolean(),
  approvalId: z.string().max(100).optional(),
})
const waiting = z.object({ t: z.literal('waiting'), id, until: time })
const result = z
  .object({ t: z.literal('result'), id, ok: z.boolean(), data: z.unknown().optional(), error: z.string().max(500).optional(), code: z.string().max(60).optional() })
  .refine(f => f.ok || (f.error !== undefined && f.code !== undefined), 'a failed result needs error and code')
const stop = z.object({ t: z.literal('stop') })
const stopRequest = z.object({ t: z.literal('stop-request') })
const ping = z.object({ t: z.literal('ping'), time })
const pong = z.object({ t: z.literal('pong'), time })
const settings = z.object({ t: z.literal('settings'), rev: z.number().int().nonnegative(), collect })
const state = z.object({
  t: z.literal('state'),
  battery: z.number().int().min(0).max(100).optional(),
  charging: z.boolean().optional(),
  network: z.enum(['wifi', 'mobile', 'none']).optional(),
  brain: z.enum(['ok', 'asleep', 'broken']),
  controlling: z.boolean(),
  stopped: z.boolean(),
  // The phone's own collect switches. The phone's switches win (docs/04 > Whose switches win): the hub's copy follows.
  collect: collect.optional(),
  // Set by the phone only for a kind whose collect switch is on and that has no source able to run.
  needs: z.partialRecord(scopeKey, z.enum(NEEDS)).optional(),
  lists: z.object({ mini: z.partialRecord(scopeKey, grantState), pc: z.partialRecord(scopeKey, grantState) }),
})

// The look of the PC's bot (docs/04 > The link protocol, "look"): what the phone draws as the same crab. The runtime
// reports it ready-made; the checks below are the same limits as the PC's `checkAddon` and `checkSprite`.
export const LOOK_LIMITS = { colours: 8, width: 28, height: 21, worn: 5, spriteMin: 8, spriteMax: 24, spriteColours: 16, spriteFrames: 3 } as const
export const LOOK_SLOTS = ['head', 'eyes', 'neck', 'feet', 'hand'] as const
export const LOOK_SPRITE_STATES = ['idle', 'blink', 'listening', 'thinking', 'working', 'done', 'error'] as const

export type LookAddon = { id: string; name: string; slot: (typeof LOOK_SLOTS)[number]; palette: Record<string, string>; art: string[]; at: [number, number] }
export type MiniLook = {
  avatar: string
  skin: string
  sprite?: { width: number; height: number; palette: Record<string, string>; frames: Record<string, string[][]> }
  worn: LookAddon[]
}

const hexColour = z.string().regex(/^#[0-9a-f]{6}$/i)
const paletteKey = z.string().regex(/^[A-Za-z0-9]$/)
const lookPalette = (max: number) => z.record(paletteKey, hexColour).refine(p => Object.keys(p).length >= 1 && Object.keys(p).length <= max, `a palette has 1 to ${max} colours`)

// Where an add-on may sit on Clawd's canvas (columns -2..25, rows -6..14), counted from the part it is placed on.
// The same rule is in the plugin's `checkAddon` and in the phone's check.
const PLACE_ORIGIN = { head: [0, 0, 0, 0], eyes: [0, 0, 0, 0], neck: [0, 0, 0, 0], hand: [21, 2, 21, 6], feet: [4, 12, 18, 12] } as const
const placedInside = (slot: LookAddon['slot'], w: number, h: number, x: number, y: number): boolean => {
  const [left, top, right, bottom] = PLACE_ORIGIN[slot]
  return left + x >= -2 && right + x + w <= 26 && top + y >= -6 && bottom + y + h <= 15
}

const lookAddon = z
  .object({
    id: z.string().regex(/^[a-z0-9-]{1,40}$/),
    name: z.string().min(1).max(40),
    slot: z.enum(LOOK_SLOTS),
    palette: lookPalette(LOOK_LIMITS.colours),
    art: z.array(z.string()).min(1).max(LOOK_LIMITS.height),
    at: z.tuple([z.number().int(), z.number().int()]),
  })
  .superRefine((a, ctx) => {
    const w = a.art[0]?.length ?? 0
    const rows = a.art.every(r => r.length === w && w >= 1 && w <= LOOK_LIMITS.width)
    if (!rows) return void ctx.addIssue({ code: 'custom', message: `art rows are all the same length, 1 to ${LOOK_LIMITS.width}`, path: ['art'] })
    const bad = a.art.join('').split('').find(ch => ch !== '.' && !(ch in a.palette))
    if (bad) return void ctx.addIssue({ code: 'custom', message: `art uses "${bad}", which is not in the palette`, path: ['art'] })
    if (!a.art.some(r => /[^.]/.test(r))) return void ctx.addIssue({ code: 'custom', message: 'art has no filled cell', path: ['art'] })
    if (!placedInside(a.slot, w, a.art.length, a.at[0], a.at[1])) ctx.addIssue({ code: 'custom', message: `the ${a.slot} item sits outside the canvas`, path: ['at'] })
  })

const lookSprite = z
  .object({
    width: z.number().int().min(LOOK_LIMITS.spriteMin).max(LOOK_LIMITS.spriteMax),
    height: z.number().int().min(LOOK_LIMITS.spriteMin).max(LOOK_LIMITS.spriteMax),
    palette: lookPalette(LOOK_LIMITS.spriteColours),
    frames: z.partialRecord(z.enum(LOOK_SPRITE_STATES), z.array(z.array(z.string()).min(1)).min(1).max(LOOK_LIMITS.spriteFrames)),
  })
  .superRefine((s, ctx) => {
    if (!s.frames.idle) return void ctx.addIssue({ code: 'custom', message: 'frames needs "idle"', path: ['frames'] })
    for (const [state, pictures] of Object.entries(s.frames))
      for (const picture of pictures ?? []) {
        const fits = picture.length === s.height && picture.every(r => r.length === s.width && [...r].every(ch => ch === '.' || ch in s.palette))
        if (!fits) return void ctx.addIssue({ code: 'custom', message: `a picture of "${state}" is not ${s.width} by ${s.height} in the palette`, path: ['frames', state] })
      }
  })

export const miniLook: z.ZodType<MiniLook> = z
  .object({
    avatar: z.string().min(1).max(20),
    skin: hexColour,
    sprite: lookSprite.optional(),
    worn: z.array(lookAddon).max(LOOK_LIMITS.worn),
  })
  .superRefine((l, ctx) => {
    if (new Set(l.worn.map(a => a.slot)).size !== l.worn.length) ctx.addIssue({ code: 'custom', message: 'one item to a slot', path: ['worn'] })
    if (l.avatar !== 'clawd' && l.worn.length > 0) ctx.addIssue({ code: 'custom', message: 'only the crab wears add-ons', path: ['worn'] })
    if (l.sprite && l.avatar !== 'custom') ctx.addIssue({ code: 'custom', message: 'only a custom bot has a sprite', path: ['sprite'] })
  }) as z.ZodType<MiniLook>

// Hub to phone, optional: on each connection and whenever the look's content changes. An older app ignores it.
const look = z.object({ t: z.literal('look'), look: miniLook })

export const linkFrame = z.discriminatedUnion('t', [
  hello, welcome, refused, pair, pairNonce, pairReveal, paired, events, ack, gap, cmd, waiting, result, stop, stopRequest, ping, pong, settings, state, look,
])

export type LinkFrame = z.infer<typeof linkFrame>
export type LinkEvent = z.infer<typeof linkEvent>
export type FrameOf<T extends LinkFrame['t']> = Extract<LinkFrame, { t: T }>

/**
 * The four words both screens show while pairing: from the hub's certificate as each side sees it, the code, and
 * both random values. The phone's value was committed to before the hub's was known, so nobody can choose them.
 */
export function pairingWords(fp: string, code: string, phoneNonce: string, hubNonce: string): string[] {
  const digest = createHash('sha256').update(`minihub-pair-v2|${fp}|${code}|${phoneNonce}|${hubNonce}`, 'utf8').digest()
  return [0, 1, 2, 3].map(i => WORDS[digest[i]!]!)
}

/** What the phone sends first: the hash of its random value, which it reveals only after the hub has sent its own. */
export const pairingCommit = (phoneNonce: string): string => createHash('sha256').update(`minihub-commit|${phoneNonce}`, 'utf8').digest('hex')

export type PairingInfo = { host: string; port: number; fp: string; code: string; name: string }

export function pairingLink(p: PairingInfo): string {
  const q = new URLSearchParams({ v: String(LINK_VERSION), host: `${p.host}:${p.port}`, fp: p.fp, code: p.code, name: p.name })
  return `minihub://pair?${q.toString()}`
}

export function parsePairingLink(uri: string): PairingInfo {
  const prefix = 'minihub://pair?'
  if (!uri.startsWith(prefix)) throw new Error('This is not a Mini Hub pairing code.')
  const q = new URLSearchParams(uri.slice(prefix.length))
  if (q.get('v') !== String(LINK_VERSION)) throw new Error('This pairing code is from another version of Mini Hub.')
  const hostPort = q.get('host') ?? ''
  const at = hostPort.lastIndexOf(':')
  const host = hostPort.slice(0, at)
  const port = Number(hostPort.slice(at + 1))
  const fp = q.get('fp') ?? ''
  const code = q.get('code') ?? ''
  if (at < 1 || !Number.isInteger(port) || port < 1 || port > 65535 || !/^[0-9a-f]{64}$/.test(fp) || !code)
    throw new Error('This pairing code is incomplete.')
  return { host, port, fp, code, name: q.get('name') ?? 'Mini Hub' }
}
