// An Android phone (docs/06 > android). Its other half is the phone app; pairing and the link are in core/src/link.
// Actions become commands over the link; the phone checks its own "From my PC" switch as well (docs/04 > Commands).

import { z } from 'zod'
import { SCOPES, type ScopeId } from '@minihub/protocol'
import { ApiFailure } from '../rules/policy.ts'
import type { Phones } from '../link/phones.ts'
import type { DeviceLink } from '../link/server.ts'
import type { Tokens } from '../link/tokens.ts'
import type { Connector } from './types.ts'

const PHONE_SCOPES = (Object.keys(SCOPES) as ScopeId[]).filter(k => SCOPES[k].connector === 'android')

export function androidConnector(d: { phones: Phones; link: DeviceLink; tokens: Tokens }): Connector {
  return {
    manifest: {
      id: 'android',
      name: 'Android phone',
      kind: 'device',
      icon: 'smartphone',
      scopes: PHONE_SCOPES,
      eventTypes: ['call', 'sms', 'chat', 'notification', 'device_state', 'app_usage', 'mini_action'],
      widgets: ['device-status', 'calls', 'messages', 'notifications', 'now-playing'],
      multiple: true,
    },
    async start() {},
    async stop() {},
    health() {
      const paired = d.tokens.paired()
      if (paired.length === 0) return { state: 'off', note: 'No phone is paired.' }
      if (!paired.some(id => d.link.connected(id))) return { state: 'down', note: 'Not at home.' }
      return { state: 'ok' }
    },
    actions: {
      status: {
        title: "Check the phone's battery and network",
        scope: 'phone.usage.read',
        risk: 'read',
        args: z.object({}).strict(),
        run: async (_args, device, how) => {
          if (!device) throw new ApiFailure(400, 'bad-request', 'Say which phone.')
          return d.phones.command(device.id, 'status', {}, how ?? { origin: 'person', approved: true }, 'phone.usage.read')
        },
      },
      // Music on the phone. The phone answers in plain text; the hub passes it on and never interprets titles.
      media_now: {
        title: 'See what music is playing on the phone',
        scope: 'phone.media.read',
        risk: 'read',
        // Polled every 30 s: a done read writes no audit row (refused, failed and waiting rows still do).
        quiet: true,
        args: z.object({}).strict(),
        run: async (_args, device, how) => {
          if (!device) throw new ApiFailure(400, 'bad-request', 'Say which phone.')
          return d.phones.command(device.id, 'media_now', {}, how ?? { origin: 'person', approved: true }, 'phone.media.read')
        },
      },
      media_control: {
        title: 'Play, pause or skip music on the phone',
        scope: 'phone.media.control',
        risk: 'act',
        args: z.object({ action: z.enum(['play', 'pause', 'next', 'previous']) }).strict(),
        describe: raw => `${(raw as { action: string }).action} the music on your phone`,
        run: async (args, device, how) => {
          if (!device) throw new ApiFailure(400, 'bad-request', 'Say which phone.')
          return d.phones.command(device.id, 'media_control', args as Record<string, unknown>, how ?? { origin: 'person', approved: true }, 'phone.media.control')
        },
      },
      media_play: {
        title: 'Play a song by name on the phone',
        scope: 'phone.media.control',
        risk: 'act',
        args: z.object({ query: z.string().min(1).max(100), app: z.string().max(60).optional() }).strict(),
        // The owner reads this in an approval card: the query is Mini's text, so it is cut short and stripped of control characters.
        describe: raw => {
          const a = raw as { query: string; app?: string }
          const app = a.app === undefined ? '' : cleanForCard(a.app, 40)
          return `play '${cleanForCard(a.query, 60)}' on your phone${app ? ` in ${app}` : ''}`
        },
        run: async (args, device, how) => {
          if (!device) throw new ApiFailure(400, 'bad-request', 'Say which phone.')
          return d.phones.command(device.id, 'media_play', args as Record<string, unknown>, how ?? { origin: 'person', approved: true }, 'phone.media.control')
        },
      },
    },
  }
}

/**
 * Text for an approval card: control, invisible and blank-looking characters (any space separator but a normal space,
 * the braille blank and the hangul filler) become spaces, runs of spaces collapse, and it is cut to `max` characters
 * (whole code points) with an ellipsis when something was cut.
 */
const cleanForCard = (text: string, max: number): string => {
  const chars = Array.from(text.replace(/[\p{Cc}\p{Cf}\p{Zl}\p{Zp}\p{Zs}⠀ㅤ]/gu, ' ').replace(/ +/g, ' ').trim())
  return chars.length > max ? `${chars.slice(0, max).join('').trimEnd()}…` : chars.join('')
}
