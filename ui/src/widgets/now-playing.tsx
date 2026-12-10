// What is playing on this PC and on the phone, one row each, with Previous / Play-Pause / Next. The PC's buttons go to the
// bot through the hub (its own "Let Mini control music" switch decides); the phone's run the phone's own action, and show
// only while the phone's "From my PC" list allows controlling its music. Titles and artists are other programs' text: they
// are shown as plain text on this screen and nowhere else.

import { useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { post } from '../app/api.ts'
import { useGrants, useMini, useMusicArt, type MiniMusic, type MiniMusicRow } from '../app/queries.ts'
import { runAction } from '../app/tickets.ts'
import { Button, Tag, Window } from '../components/look/index.ts'
import { visible } from '../components/look/plainText.tsx'

type Action = 'play' | 'pause' | 'next' | 'previous'

const WAIT_SECONDS = 30

/** The row shown for a device: what is playing, else what the bot calls current, else what is paused. A stopped player has no row. */
const pickRow = (rows: MiniMusicRow[], device: 'pc' | 'phone'): MiniMusicRow | undefined => {
  const own = rows.filter(r => r.device === device && r.status !== 'stopped')
  return own.find(r => r.status === 'playing') ?? own.find(r => r.current) ?? own[0]
}

/** One quiet line for a reason the phone has no row, or none when the phone is simply not there (no phone, or no Mini Hub on this PC). */
const phoneReason = (music: MiniMusic): string | undefined => {
  if (music.phone === 'off') return music.phoneNote ? (/^phone\b/i.test(music.phoneNote) ? music.phoneNote : `Phone: ${music.phoneNote}`) : "Phone: Music is off in the phone's Permissions"
  if (music.phone === 'needs-access') return 'Phone: needs notification access'
  return undefined
}

/** The album picture, 56 x 56 and rounded, or a musical note while there is none. The only image source here is the JPEG the hub fetched by id. */
function Cover({ id }: { id: string | null }) {
  const art = useMusicArt(id)
  const box = 'flex h-14 w-14 shrink-0 items-center justify-center overflow-hidden rounded-control border border-line bg-soft text-ink-3'
  if (!art.data) {
    return (
      <div className={box} aria-hidden="true">
        ♪
      </div>
    )
  }
  return (
    <div className={box}>
      <img src={art.data} alt="" width={56} height={56} className="h-14 w-14 object-cover" draggable={false} />
    </div>
  )
}

export function NowPlayingTile() {
  const client = useQueryClient()
  const mini = useMini()
  const grants = useGrants()
  const [busy, setBusy] = useState<string | null>(null)
  const [said, setSaid] = useState('')

  const m = mini.data
  const music = m?.music
  // The phone's buttons show when its "From my PC" list lets the PC control its music (a phone that has not reported yet shows none).
  const phoneGrants = (grants.data?.items ?? []).filter(g => g.scope === 'phone.media.control' && g.phone !== undefined && g.phone.pc !== 'off')
  // Which phone: the only one holding the grant, or with several the one whose own row lets the PC act without asking (else the first).
  const phoneRow = phoneGrants.length === 1 ? phoneGrants[0] : (phoneGrants.find(g => g.phone?.pc === 'on') ?? phoneGrants[0])
  const phoneDevice = phoneRow?.target
  // The phone asks its owner for each press when its "From my PC" list says ask.
  const phoneAsks = phoneRow?.phone?.pc === 'ask'

  const press = async (device: 'pc' | 'phone', action: Action) => {
    setBusy(`${device}:${action}`)
    setSaid(device === 'phone' && phoneAsks ? 'Waiting for you on the phone.' : '')
    try {
      if (device === 'pc') {
        const r = await post<{ text?: string }>('/v1/mini/music/control', { action })
        setSaid(r.text?.trim() || 'Done.')
      } else {
        const t = await runAction({ connector: 'android', name: 'media_control', ...(phoneDevice ? { device: phoneDevice } : {}), args: { action } }, WAIT_SECONDS)
        const waiting = phoneAsks || t.waitingFor === 'phone'
        setSaid(!t.done ? (waiting ? 'Waiting for you on the phone.' : `Not finished after ${WAIT_SECONDS} seconds.`) : t.ok ? 'Done.' : (t.error ?? 'That did not work.'))
      }
    } catch (e) {
      setSaid((e as Error).message)
    }
    setBusy(null)
    void client.invalidateQueries({ queryKey: ['mini'] })
    setTimeout(() => void client.invalidateQueries({ queryKey: ['mini'] }), 1500)
  }

  if (mini.isPending) return <Window title="Now playing" state="loading" />
  if (mini.isError) return <Window title="Now playing" state="error" error={mini.error.message} onRetry={() => void mini.refetch()} />
  if (!m?.running) return <Window title="Now playing" state="empty" emptyText="Mini isn't running." />
  if (!music) return <Window title="Now playing" state="empty" emptyText="This version of Mini does not report what is playing." />
  if (!music.show) return <Window title="Now playing" state="empty" emptyText="Show what's playing is off in the bot." />

  const rows = [pickRow(music.now, 'pc'), pickRow(music.now, 'phone')].filter((r): r is MiniMusicRow => r !== undefined)
  const reasons = [
    music.failed ? "Mini can't read what is playing on this PC right now." : undefined,
    rows.some(r => r.device === 'pc') && !music.control ? 'PC: Let Mini control music is off.' : undefined,
    phoneReason(music),
  ].filter((r): r is string => r !== undefined)

  const buttons = (row: MiniMusicRow) => {
    const allowed = row.device === 'pc' ? music.control : phoneGrants.length > 0
    if (!allowed) return null
    const playing = row.status === 'playing'
    const toggle: Action = playing ? 'pause' : 'play'
    const items: Array<{ action: Action; glyph: string; label: string; can: boolean }> = [
      { action: 'previous', glyph: '⏮', label: 'Previous', can: row.can.previous },
      { action: toggle, glyph: '⏯', label: playing ? 'Pause' : 'Play', can: playing ? row.can.pause : row.can.play },
      { action: 'next', glyph: '⏭', label: 'Next', can: row.can.next },
    ]
    return (
      <div className="flex shrink-0 gap-1.5" role="group" aria-label={`${row.device === 'pc' ? 'PC' : 'Phone'} music controls`}>
        {items.map(b => (
          <Button
            key={b.action}
            size="sm"
            aria-label={b.label}
            title={b.label}
            busy={busy === `${row.device}:${b.action}`}
            disabled={!b.can || busy !== null}
            onClick={() => void press(row.device, b.action)}
          >
            {b.glyph}
          </Button>
        ))}
      </div>
    )
  }

  return (
    <Window title="Now playing" state="ready">
      {rows.length === 0 && <p className="text-small text-ink-2">Nothing is playing.</p>}
      {rows.map(row => (
        <div key={row.device} className="flex items-center gap-3">
          <Cover id={row.artId} />
          <div className="min-w-0 flex-1">
            <div className="flex min-w-0 items-center gap-2">
              <Tag tone="muted">{row.device === 'pc' ? 'PC' : 'Phone'}</Tag>
              <p className="truncate text-body font-bold" title={visible(row.title)}>
                {visible(row.title) || 'Unknown title'}
              </p>
            </div>
            <p className="truncate text-small text-ink-2">{visible([row.status === 'playing' ? 'Playing' : 'Paused', row.artist, row.app].filter(Boolean).join(' · '))}</p>
          </div>
          {buttons(row)}
        </div>
      ))}
      {reasons.map(r => (
        <p key={r} className="text-micro text-ink-3">
          {r}
        </p>
      ))}
      <span role="status" className={said ? 'text-small text-ink-2' : 'sr-only'}>
        {said}
      </span>
    </Window>
  )
}
