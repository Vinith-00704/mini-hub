# Mini Music Card: report for the owner

Date: 2026-12-10. Mini Bot plugin 0.9.10 (runtime version 11, unchanged), settings version 8, phone app 0.5.4 (versionCode 9), Mini Hub 0.1.0 (core and dashboard changed, no version change; **the installer has NOT been rebuilt**: see "Update steps"). Design: `docs/superpowers/specs/2026-12-10-mini-music-card-design.md`. Plan: `docs/superpowers/plans/2026-12-10-mini-music-card.md`.

Short version: the card, the singing, the swap, the new setting, the phone's album art and the Hub tile's album art are all built. Tasks 1 and 2 were committed locally in the plugin repository after review; Task 3 (phone art, Hub tile art, keeping pictures away from Claude, docs, release) is left in the working trees for the controller to review and commit. **Nothing is pushed, nothing is installed, and nothing was run on your screen with a real player or on a real phone.** Your hand test is the first real run of every visual part. **The Hub tile's pictures need the Mini Hub installer rebuilt and run; the phone's pictures also need the new APK installed.**

## What changed

Plugin repository (`F:\mini-hub` where it says hub or phone).

| # | What | Where |
|---|---|---|
| 1 | The card window (picture, title, artist, ⏮ ⏯ ⏭), PC album art read by the helper and kept in memory, the setting **Hold the card** (`music.cardHold`, settings version 8), the Music page choice, the one-line strip removed | plugin `a7decae` |
| 2 | The crab holds the card with its right arm, sings with a mic in the left hand (mouth, sway), swaps cards when the song changes, tucks the card away for real activity | plugin `839c4ae` |
| 3a | **Phone art:** `media_now` carries a 96 x 96 JPEG (at most 12 KB) of the playing song's album art; the PC runtime keeps it in memory under a short id | phone `MediaWatcher.kt`, plugin `runtime/lib/music.mjs` |
| 3b | **Hub tile art:** the connector keeps each row's picture id, fetches the picture from the bot by id (token, 3 s, 40 KB, JPEG only), a person-only route hands it to the tile, the tile draws a 56 x 56 rounded picture with a note placeholder | hub `core/src/connectors/mini.ts`, `core/src/api/routes/mini.ts`, `ui/src/app/queries.ts`, `ui/src/widgets/now-playing.tsx` |
| 3c | **Pictures never reach Claude:** `hub_act` takes `art`, any `data:image` text and long base64 out of the phone's music answers before it shows them; Claude's `music_now` never had pictures | plugin `hooks/lib/hub.ts` |
| 3d | Two small overlay fixes from the Task 2 review: a fall now clears the shelved pose; a held card on a crab left "in the air" by an early-ended walk makes it fall instead of hovering | plugin `runtime/overlay/MovePlayer.cs` |
| 3e | Release: plugin 0.9.10, phone 0.5.4 (versionCode 9), docs (README Music, `07`, `08`, `10`), Phase 5/7 version reservations moved up by one | see "Decisions" |

### How the pictures travel

PC player -> the helper (128 px, 24 KB cap, read only when the song changes) -> runtime memory (40 KB cap, JPEG only) -> the card on your screen. Phone player -> `media_now` (96 px, 12 KB, playing row only, nothing remembered between asks) -> the hub -> the PC runtime (40 KB cap, JPEG only, memory) -> the Hub's tile through `GET /v1/mini/music/art?id=`. `/v1/state` carries only a 16-character id per row, never a picture. Not saved to disk, not logged, not sent to Gemini, not shown to Claude.

## Decisions taken

1. **Phone art only in `media_now`, playing row only** (as the spec says); the picture is made each time it is asked, with no "changed since last time" memory on the phone. The runtime names it by a hash of its own bytes.
2. **`hub_act` strips pictures** from every `media_*` answer of the phone before wrapping them as data; it removes an `art` key at any depth, any `data:image` string, any long base64 run, and also scrubs the final text.
3. **Version renumbering (every edit):**
   - `docs/superpowers/plans/2026-11-23-phone-control.md` (Phase 5): Global Constraints now name the card job and its `versionCode = 9` / settings version 8; Phase 5's phone build is now `versionCode = 10` (was 9, in the Global Constraints, the Files list and the install step, which now installs over 0.5.4 / `versionCode = 9`).
   - `docs/superpowers/plans/2026-11-23-finishing.md` (Phase 7): the Phase 5 line in the inventory `versionCode = 9` -> 10; Phase 7's `versionCode = 10` -> 11 in four places (versions line, files list, version line, inventory).
   - `docs/10-build-plan.md`: the Mini Music entry no longer states the phone codes; a new Mini Music Card entry says Phase 5 is `versionCode = 10` and Phase 7 `versionCode = 11`.
   - No plan reserved settings version 8, so nothing else moved there (the Phase 5 plan now records that 8 is taken and a settings change in Phase 5 would be 9). The runtime numbers (Phase 5 = 12, Phase 6 = 13) and the plugin's reserved 0.10.0 and 0.11.0 are unchanged.
4. **One existing test file edited minimally:** `core/test/api.test.ts`'s fake bot gained `musicArt: async () => null`, because `MiniLink` gained that method and the type check would otherwise fail. No test was added.

## Where things are

- **The card:** above the crab, while a song starts or changes (default), or all the time. **Customize > Music > Hold the card.**
- **Mini Hub > Home tile "Now playing":** each row (PC, phone) has a 56 x 56 album picture beside the title.
- **README.md > Music:** the owner's guide, now with the card, the two hold modes, the singing, the swap and the privacy of pictures.
- `docs/07-dashboard-design.md` (tile art), `docs/08-android-app.md` (art in `media_now`).

## Your checklist (hand test)

Use your own player and your own phone. If a step shows something different, stop and tell me which step. Settings: Customize > Music, Show on (and Control on for the buttons).

**The card (PC)**

1. Play a song in a browser tab or Spotify. Within a second or two the crab raises its right arm and a card rises from behind it and settles above its head: picture (or a note), title, artist, ⏮ ⏯ ⏭.
2. Do nothing: about 10 seconds after it appeared the card slides down behind the crab and disappears, the arm lowers.
3. Set **Hold the card** to **All the time**. The card stays up while the song plays, and stays when you pause. Stop the player: it tucks away about 10 seconds after the session ends. Set it back to **When a song starts or changes**.
4. Press ⏮, ⏯ and ⏭ on the card: each works (needs **Let Mini control music**). Each press restarts the 10 seconds. With Control off there are no buttons and the picture, title and artist still show.
5. **Singing:** while the card is held and the song plays, the crab holds a small mic in its left hand, its mouth opens and closes in a fixed beat and it sways a little more. Pause: the mic comes down, the mouth closes, the card stays.
6. **Swap:** with the card up, skip to the next song once: the old card drops behind the crab, the crab reaches behind its back and pulls up a new card (about 1.2 s). Skip twice quickly: one swap, ending on the newest song.
7. **Drag** the crab while the card is up: the card goes with it and does not tuck away.
8. **Claude working / listening:** give Mini a task. The card tucks away at once. When it ends, in "all the time" mode the card comes back; in the default mode it appears once if a song is still playing.
9. The crab is hidden or asleep: no card. Computer control showing its frame: no card.
10. Try another look (robot, cat): the card shows with a hop and a lean, no mic.
11. Take a screenshot with Windows' own tool or ask Mini to look at the screen: the card is not in it.

**The Hub tile (needs the rebuilt installer, and for the phone the new APK)**

12. Open Mini Hub with a PC song playing: the **Now playing** tile shows the PC row with the album picture (or a note when the player gives none).
13. Play something on the phone (phone app 0.5.4 installed, notification access given, music switches On as in the Mini Music report). Within about 30 seconds the phone row shows its picture. Pause the phone's song: the row stays and shows a note (the picture is only sent while playing).
14. Ask Mini (in the bot) "what is playing?": the answer lists titles and artists and no picture or long text.

## Update steps

**The PC, plugin:** after you push, `claude plugin marketplace update claude-mini-bot`, then `claude plugin update mini-bot`, then `/mini-bot stop` and `/mini-bot start` (needed: the runtime is still version 11, so a running older Mini is not seen as outdated and keeps the old code until it is restarted). The settings version is now 8: an older session's copy of your settings cannot erase **Hold the card**.

**The PC, Mini Hub:** rebuild the installer from `F:\mini-hub` with `npm run build:shell`, then run `shell\src-tauri\target\release\bundle\nsis\Mini Hub_0.1.0_x64-setup.exe` over the old one. The tile's pictures exist only after this rebuild.

**The phone:** the APK was built, **not** installed: `F:\mini-hub\android\app\build\outputs\apk\release\app-release.apk` (0.5.4, versionCode 9), with `adb install -r` or by copying it to the phone. Without it the Hub tile's phone row simply has no picture.

## What is NOT verified

- **Everything on screen.** The card, the arm, the mic, the mouth, the swap and the tuck-away were compiled (the overlay compile check) and reviewed as code, but not watched on your screen. The mic and the reach pose are the least polished (noted in the Task 2 review): they need your eyes.
- **A real phone.** The phone's picture code (choosing the bitmap, cutting it square, scaling, stepping the JPEG quality down to 12 KB) was compiled by the Android build and its existing unit tests ran, but no real player's picture went through it. Some players publish no bitmap at all: the row then shows a note.
- **A real Hub tile.** The connector's picture fetch and the type checks were run against fakes; the tile was not opened in a browser.
- **Real players on the PC:** Spotify and browsers publish pictures in different sizes; only the helper's reading of Windows' own thumbnail was tested by the Task 1 builder against what that machine had.
- **Pictures never reaching Claude** was checked by running Claude's `hub_act` path against a fake hub for four shapes of answer (see the Task 3 report) and by reading the code; no real Claude turn was run.

## Known small problems

From the Task 1 and 2 reviews (details in `.superpowers/sdd/2026-12-10-mini-music-card/`):

- A new title on the same cover shows the previous cover until the next read; a failed picture read is not retried; the control press can feel slow behind a slow media read.
- In "all the time" mode the toggle icon on the Music page can stay stale for a moment after the session ends; the card has square-ish rather than rounded corners in places; the card blinks once when Show is turned on (the helper restarts).
- The bubble can outlast a card's fall by about one fall's length.
- The phone's row has a picture only while the phone plays (by design: only the playing row carries one).
- One disclosure from Task 1: its practice runtime may have made one read-only `media_now` request to your real Mini Hub before the rule to use temporary data folders was added. Nothing was changed by it.

## Whole-build review

One reviewer read Task 3 in full and scanned the whole card job for cross-task defects. Verdict: ready to install, no Critical or Important findings. It checked that pictures never reach Gemini, Claude, logs, disk or `/v1/state`; that every hop caps the picture size and accepts JPEG only; that the names match end to end (helper, runtime, overlay, Hub, tile); the version numbers; and that this report is honest. Left on purpose: a stale cover for up to 2 s after a song change, a failed picture fetch not retried until the next song, square card corners, a one-time card blink when Show is turned on, and the mic and reach poses being the least polished. Spotify and YouTube Music on Android often publish no picture to other apps, so their phone row may show the note. Nothing was watched on screen or run on the phone.
