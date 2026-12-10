# Mini Music card: the crab holds a media card, sings with a mic, and swaps cards when the song changes

Date: 2026-12-10. A follow-up to `2026-12-10-mini-music-design.md` (Mini Music, plugin 0.9.9, built, reviewed and installed). It changes how the PC shows what is playing and adds album art. Where this document and the Mini Music design disagree, this one wins.

Work lands in three places:
- the Mini Bot plugin, `F:\claude mini-bot`: the Windows helper (`runtime/music/media.ps1`), `runtime/lib/music.mjs`, `shared/config.mjs`, the overlay (`runtime/overlay/*.cs`: `Clawd.cs`, `MovePlayer.cs`, `Wardrobe.cs`, `NowPlayingStrip.cs` which the card replaces, `MusicPage.cs`, `App*.cs`);
- the phone app, `F:\mini-hub\android`: album art in the media rows;
- Mini Hub, `F:\mini-hub`: the tile (`ui/src/widgets/now-playing.tsx`) and the connector (`core/src/connectors/mini.ts`).

## Intent

The owner, after trying the one-line strip, showed a screenshot of Windows' own media card (thumbnail, title, artist, ⏮ ⏯ ⏭, a close button) and asked, in their words: "I want the mini-bot to hold a card like this above its head with its hand. That card should have the name of the song, thumbnail of the song, artist, and also an option to pause, rewind and next. And also it should be there in the Mini Hub, like what song is playing."

Then: "It could hold it up when a song starts or changes, and also give an option for it to hold all the time. And if it is holding the card I want it to do a cool animation like it singing the song by holding a mike and opens and closes its mouth. Add this animation to it while I am listening to a song. And if the song changes I want the bot to do another action like putting the old card behind it and taking up a new card from its back. Make sure that those actions suit the mini-bot."

"Rewind" means **previous song** (the ⏮ in their screenshot). The owner agreed to the sketch and to the calls under "Decisions" below.

## Goals

1. When a song starts or changes on the PC, the crab raises one arm, a card rises from behind it and settles above its head. The card shows the album art, title, artist, and ⏮ ⏯ ⏭ buttons.
2. While the card is held and the music plays, the crab sings: its other hand holds a mic, its mouth opens and closes, and the body sways gently to the beat of a fixed rhythm (it does not analyse the audio).
3. When the song changes while the card is held, the old card drops down behind the crab, the crab reaches behind its back, and a new card is pulled up into place.
4. Customize > Music has one new choice, **Hold the card: when a song starts or changes / all the time**. The default is "when a song starts or changes", and the card is tucked away about 10 seconds after it appears.
5. The Mini Hub "Now playing" tile shows the album art for the PC row and the phone row.
6. The phone's album art reaches the PC and the Hub (shrunk), so the tile can show it.

## Non-goals

- A moving progress bar, seek, volume, or a close (×) button on the card (the crab's own tuck-away does that). The card's three buttons are ⏮ ⏯ ⏭.
- Listening to the audio. The sway follows a fixed rhythm, not the sound.
- The card on the phone, or the crab singing on the phone. The phone's crab is unchanged.
- Album art for any use other than showing it: not sent to Gemini, not sent to Claude, not saved to disk.
- Cover-art lookup from the internet. Only the picture the player itself publishes.
- A card for the phone's song. The card shows the PC's song (the strip rule, R6); the phone's song shows on the Music page line and the Hub tile.

## Anti-goals: it fails even if it works when...

- an album picture is saved to disk, logged, put in a screenshot Claude or Mini takes, sent to Gemini or Claude, or shown anywhere but the owner's own screen (the card is excluded from screen capture, like the strip);
- the crab covers the card, or the card covers the crab, or it takes the keyboard focus from what the owner is doing;
- the card cannot be dismissed or the crab gets stuck holding it (a stuck animation, a card left behind after the song stops, the crab stuck mid-reach);
- a huge or broken picture slows the runtime, the helper or the Hub (the picture is capped and shrunk before it travels);
- the new animations make the crab look broken: they must use the crab's own parts and style.

## Decisions the owner made (this conversation)

- A card above the crab's head, held with its hand; name, thumbnail, artist, ⏮ ⏯ ⏭; also in the Hub.
- Shown when a song starts or changes, tucked away after about 10 seconds; an option to hold it all the time.
- While holding and listening: sing with a mic, mouth opening and closing.
- On a song change: the old card goes behind the crab and a new one is taken from its back.
- The crab's actions must suit the Mini Bot (its own pixel style and parts).

## Decisions I made (agreed by the owner in the sketch)

- While it holds the card the crab stays where it is (still draggable); it roams again after it tucks the card away. In "all the time" mode it stays put.
- The one-line strip goes away; the card replaces it. If the crab is hidden or asleep, no card shows.
- The card is the PC's song only; the Hub tile shows both devices, each with its thumbnail.

## Calls I made after the builder check (the owner can change any)

- **Other looks** (robot, cat, ghost, bunny, custom pixel bots): they show the card above their head with only a one-cell hop and a lean; they do not sing, hold a mic or swap with arm poses (the card itself still drops and rises). Only the Clawd crab gets the arm, mic and mouth poses. No new drawings for the other looks.
- **Which arm:** the crab's RIGHT arm holds the card (the existing "one-up" part; its hand slot is on that arm). The mic is held in the LEFT hand, drawn only while singing, as a PC-only prop (a new PC-only left-arm-up value and a mic prop, never saved as a wardrobe item, not part of the shared part vocabulary that moves, teach and design_move validate, and not drawn on the phone). A worn hand item on the right hand is hidden while the card is held and comes back when the card is tucked away.
- **Song starts while the crab is away or in a move:** walking or standing: it stops and holds the card where it stands (if there is no room above its head the card shows beside it and nothing is raised). Sit, hang, peek or nap (an edge pose): the card waits until the move ends (a nap ends when it wakes), then appears if that song is still playing.
- **Drag:** the card follows the crab while it is dragged and does not tuck away (this replaces the "drag tucks the card away" line in Section 5). The real activity poses (listening, working, a question card, the computer-control frame) tuck it away at once; after they end, in `'change'` mode the card appears once if a song is still playing and its change was missed; in `'always'` mode it returns.
- **What counts as a song:** every media session with a title, as the old strip did (a browser video counts). A repeat of the same title and artist is not a change unless the session went stopped then playing again.
- **Pictures are not in `/v1/state`:** state carries only a short art id (a hash of the picture) per row. The overlay fetches the picture with a new overlay-key route `GET /v1/music/art?id=<id>` once per change and caches only the last one in memory; the Hub's `mini.ts` connector fetches it the same way through a new person-only route. The helper reads the thumbnail only when the title or artist changes (plus one retry within 5 seconds if it came back empty), not every second.
- **Phone art:** only `media_now` carries it, always for the playing row only (96 x 96 JPEG, at most 12 KB, no shared "changed since last time" state on the phone). `media_control` and `media_play` replies never carry pictures. Claude's route to the hub (`hooks/lib/hub.ts` `hub_act`) strips any `art` field and any `data:image` string from android media results, so a picture can never reach a model; the runtime's own hub client keeps it.

## Constraints

- The overlay is C# 5. The crab's art is the 24 x 15 cell sprite in `Clawd.cs` with parts (eyes, arms, feet, hop, lift, lean, squash) and add-on slots (head, eyes, neck, hand, feet); a move sets the parts through `look.Override`. The phone draws the same crab from `ClawdArt.kt`; the two must still agree for everything that existed before (the singing pose, mouth and mic are PC-only and must not change how the phone draws the crab, but the shared description of the crab in the docs should say they exist).
- The card is its own top-level window (like `NowPlayingStrip`/`FocusBadge`): no focus stealing (`NoActivateForm`), kept out of screen capture (`WDA_EXCLUDEFROMCAPTURE`, and listed in both capture-exclusion Form arrays), included in the avoid lists, and it follows the crab every frame.
- Windows exposes the current media session's picture through its media API (`GlobalSystemMediaTransportControlsSessionMediaProperties.Thumbnail`). It must be read inside the existing helper, shrunk, and sent to the runtime as a small image.
- Phone pictures come from the media session metadata (`MediaMetadata` bitmap keys). They are shrunk on the phone before they leave it.
- Nothing about the picture goes through any path that leads to Gemini or Claude. The Claude `music_now` tool does not return pictures.
- No new tests, no Playwright suites; the owner tests by hand. Reviews and subagents on Sonnet 5.5, effort high.

## Approaches considered

- **A. Card as its own window, crab with new poses (picked).** Readable text, a real picture and real buttons need a real window, not pixel art. The crab gets poses, a mic and a mouth drawn from its own parts. The card window is animated (rising, dropping behind the crab, pulled up) in step with the crab's poses.
- **B. Draw the whole card as pixel art inside the crab's window.** Would match the crab's style but cannot hold a readable title, a real album picture or clickable buttons. Rejected.
- **C. Keep the one-line strip and add art to it.** Does not give the holding, singing or swapping the owner asked for. Rejected.

## Design

### 1. Album art, PC

The helper (`media.ps1`) reads the current session's thumbnail, decodes it, scales it to at most 128 x 128 (keeping the aspect ratio), re-encodes it as JPEG (quality about 75, at most 24 KB), and adds it to the session row as `art` (base64) only when the picture changed (a hash of the bytes, so it is not resent every second). It must give up quietly after 3 seconds on a slow thumbnail and never block the list. The runtime keeps the picture in memory only, on the matching row: `now[].art` (a data string), cleared with the row. `snapshot()` carries it only when Show is on. It is never written to disk or logged.

### 2. Album art, phone

The phone's `MediaWatcher` adds a 96 x 96 JPEG (at most 12 KB) of the session's album art to each row of `media_now`'s reply when the phone has one, and only when the session's picture changed since the last poll (the hub's poll is every 30 seconds; the phone keeps a hash of the last one it sent). The runtime passes it through to `now[].art` for `device:'phone'` rows. If the picture is too big or missing, the row simply has no art.

### 3. The card

A new `MusicCard` window replaces `NowPlayingStrip`. Layout, in the bot's own palette and fonts: a rounded card about 320 x 96, the album art square on the left (a small musical-note placeholder when there is none), the title in bold on one line with an ellipsis, the artist below it in a muted colour, and ⏮ ⏯ ⏸ ⏭ drawn as shapes (as the strip does; ⏯/⏸ shows what a press will do). Buttons post `/v1/music/control` with `device:"pc"` and are dimmed by the row's `can` flags, and are hidden unless **Let Mini control the music** is on (the title and art still show with Show on).

Where it sits: centred above the crab's head, its lower edge a few pixels above the raised hand, shifted sideways only to stay on screen, never covering the crab (if there is no room above, it shows beside the crab and the crab holds nothing up). It follows the crab every frame, including while the crab hops, sways, is dragged or moves.

### 4. Hold, tuck away, "all the time"

New setting `config.music.cardHold`: `'change'` (default) or `'always'` (added to `shared/config.mjs` as part of `music`, with validation, normalisation, sync rule and `fields.ts`, `CONFIG_VERSION` 8; it is not an owner-only gate because it only changes how the card is shown).
- `'change'`: the card appears when a song starts (nothing was playing, now something is) and when the title or artist changes, stays about 10 seconds, then is tucked away. Pausing keeps it up until the 10 seconds end; a new song brings it back. Clicking a card button restarts the 10 seconds.
- `'always'`: the card stays up while something is playing or paused with a session, and is tucked away 10 seconds after the session ends.
- In both modes the card is hidden when **Show what's playing** is off, the music grant is not held, the bot is hidden or asleep, or computer control is showing its frame.
- The Customize > Music page gets the choice as two radio-style options under the Show switch.

### 5. The crab's actions (all drawn from the crab's own parts)

- **Raise** (card appears): the left arm goes up (the existing arms-up part, one-up form), a card rises from behind the crab's head into place (about 0.4 s, eased); a small hop of one cell as it lands.
- **Hold**: that arm stays up under the card's edge; the body sways one cell left and right slowly (about every 1.6 s); eyes open, blink now and then.
- **Sing** (while the music is playing, the card is held): the right hand holds a mic (a small hand add-on drawn the same way as other hand items, drawn only for this move and not saved as a wardrobe item), a **mouth** (a new dark part, 2 x 1 cells under the eyes, drawn over the body, opens to 2 x 2 and closes, a few times a second in a fixed pattern, with short pauses), and the sway is a little bigger. When the song is paused the crab lowers the mic, closes its mouth, keeps the card.
- **Swap** (the title or artist changes while the card is held, or a new song starts while the old card is still up): the old card drops about one card height and slides behind the crab (it is hidden behind the crab's own window), the crab turns its arms down and "reaches behind" (arms back, a one-cell lean away from the card's side, eyes glance at the card), then pulls a new card up from behind it into the held position, with the same landing hop. About 1.2 seconds in all. If the song changes again during a swap, the swap restarts with the newest song and never queues more than one.
- **Tuck away**: the card slides down behind the crab and disappears, the arm lowers, the mic is put away (the mic disappears with the hand lowering), the mouth closes. About 0.5 s.
- **Priorities**: any real activity pose of the bot (listening, working, a moved-by-the-owner drag, a question card, the computer-control frame) wins: the card is tucked away at once and returns after it is over if the mode is `'always'` or the song changes. Moves the bot makes by itself (roaming, sitting, napping) do not start while it holds the card. **Hold** and **Sing** use the same part-setting mechanism as moves (`look.Override`); builders must not add a new drawing path for the crab's body.
- The mouth, the mic and the sway are PC-only drawing; the phone's `ClawdArt.kt` and its docs are unchanged except for one line in the shared crab description saying the PC crab has these extra parts.

### 6. The Hub tile

`now-playing.tsx` shows the album art (a 56 x 56 rounded square, with a note placeholder) beside the title, artist and buttons for each row. `core/src/connectors/mini.ts` `read()` keeps `now[].art` only if it is a short `data:image/jpeg;base64,` string within the size cap (re-checked: at most 40 KB), drops anything else, and the type is mirrored in `ui/src/app/queries.ts`. Rendering is an `<img>` with that `data:` source only (never any other URL).

### 7. Privacy and safety

- Pictures are third-party data. They live in memory on the matching row, in `/v1/state` (the owner's own screen and the Hub's person-only route), and nowhere else. `/v1/state` already carries titles under the same rule.
- No hook, Gemini tool, log line or file receives `art`. `music_now` for Claude returns no pictures. The card is excluded from screen capture.
- Size caps are enforced at each hop: helper (24 KB), phone (12 KB), runtime (drops a row's art above 40 KB), hub (40 KB).

## What the builder decides

- The helper's way of decoding and shrinking the picture inside Windows PowerShell 5.1 (System.Drawing is available; the stream bridge from WinRT is the builder's to write), the polling and hashing detail, and the exact art protocol field names beyond `art`.
- The card's exact size, fonts, corner radius and colours in the bot's palette; the easing; the exact frame timings of the actions above within the times given.
- The mouth's exact cells and how the hand-held mic is drawn (a small pixel mic with a handle and a rounded head).
- How `MusicCard` shares code with the old strip's placement and avoid logic (delete `NowPlayingStrip` once replaced).
- Where the card's rise/drop is clipped so it appears to come from behind the crab (window order or clipping).

## Order of work

1. Album art in the helper, runtime and snapshot, with the size caps; the PC card window with title, artist, art and buttons, placed above the crab, replacing the strip, with the hold/tuck-away timing and the new setting and Music page choice. The crab raises an arm and hops. (A finished, usable card.)
2. The crab's singing: mic, mouth, sway.
3. The swap animation and the priorities with other poses.
4. Phone album art, hub connector, and the Hub tile art.
5. Docs, README, the owner's report, whole-build review, release (plugin 0.9.10 or 0.10.0 as the builder finds free after Phase 5's reserved numbers; update the Phase 5 reservations).

## Not tested yet

None of this is built. The owner tests by hand: play something, watch the card rise and tuck away; pause, next, previous from the card; skip a song while the card is up and watch the swap; switch to "all the time"; check the singing; check the Hub tile art for the PC and the phone.
