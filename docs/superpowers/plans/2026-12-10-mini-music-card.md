# Mini Music Card Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Replace the one-line now-playing strip with a media card (album art, title, artist, ⏮ ⏯ ⏭) that the crab holds above its head, sings to with a mic, and swaps when the song changes; show album art in the Hub tile too.

**Architecture:** The Windows helper adds a small JPEG of the current session's thumbnail; the runtime keeps it in memory and exposes only an art id in state plus a fetch route. A new `MusicCard` overlay window replaces `NowPlayingStrip` and is driven by a small card state machine (raise, hold, sing, swap, tuck) that sets the crab's parts through the existing `PoseOverride`. The phone adds a 96 px picture to `media_now`; the hub fetches art through the runtime and the tile shows it.

**Tech Stack:** Node 24 runtime (no packages), Windows PowerShell 5.1 helper (WinRT + System.Drawing), C# 5 WinForms overlay, Kotlin (Android), Mini Hub core/ui (TypeScript, zod, React).

**Spec:** `F:\mini-hub\docs\superpowers\specs\2026-12-10-mini-music-card-design.md` (read it whole, including "Calls I made after the builder check"; it overrides the Mini Music design where they differ).

**Repos and commits:** plugin `F:\claude mini-bot`, hub `F:\mini-hub`. The controller commits after each reviewed task, message `feat(0.9.10 card N/3): <what>`. Never push.

## Global Constraints

- All subagents: Sonnet 5.5, effort high. No new test cases or suites, no Playwright; verification = existing suites, tsc, overlay compile check, headless scripts/practice runs in the scratchpad (the session scratchpad folder), never the owner's real data or running Mini.
- Picture caps: helper JPEG ≤ 128×128 and ≤ 24 KB; phone JPEG 96×96 ≤ 12 KB; runtime and hub drop any picture over 40 KB. Pictures live in memory only, never on disk or in logs.
- Pictures never in `/v1/state` (only an `artId`), never to Gemini, never to Claude (`hooks/lib/hub.ts` `hub_act` strips `art` and any `data:image` string from android media results; `music_now` returns no pictures).
- The card window: `NoActivateForm`, `WDA_EXCLUDEFROMCAPTURE`, in both capture-exclusion Form arrays and the avoid lists; follows the bot every frame; buttons post `/v1/music/control` with `device:"pc"`, hidden unless `music.control`, dimmed by `can`.
- Setting `config.music.cardHold`: `'change'` (default) | `'always'`; `CONFIG_VERSION` 8 (check the Phase 5/6/7 plans and `docs/10-build-plan.md` for a reserved CONFIG_VERSION 8 and move those reservations up by one if present). Runtime `VERSION` stays 11.
- Plugin version 0.9.10. Phone app versionCode 9 / versionName 0.5.4; Phase 5/6/7 reserved phone versions move up by one (Phase 5 → 10, Phase 7 → 11) in their plans and `docs/10-build-plan.md`.
- Crab poses only through `PoseOverride` (Painter.cs) / Clawd parts; the left-arm-up value and the mic prop are PC-only and must not enter the shared move vocabulary validated by moves/teach/design_move, nor `ClawdArt.kt`. Other looks get the card with a hop and lean only.
- C# 5 only (no `?.`, `$""`, `=>` members, `nameof`).

## Review Focus

1. **A song with no picture, a broken picture, or a 5 MB picture** → card shows a note placeholder; nothing slows or crashes; caps hold at every hop (T1, T3).
2. **Rapid skips (next pressed 5 times fast)** → one swap runs, restarting with the newest song; never queues; never leaves two cards or a stuck reach (T2).
3. **The crab is busy (listening, working, a question card, computer control) or dragged while the card is up** → busy tucks it at once; drag carries it; after busy ends the card returns per the mode rules (T2).
4. **Near the top or a side of the screen / no room above** → card shows beside the crab and nothing is raised; never off-screen, never covering the crab (T1).
5. **Show switched off, grant dropped, bot hidden or asleep mid-animation** → card disappears at once and the crab returns to its normal pose (T1, T2).

---

### Task 1: Album art on the PC, the card window, hold timing and the setting (plugin)

**Files:** Modify `runtime/music/media.ps1`, `runtime/lib/music.mjs`, `runtime/lib/runtime.mjs` (route, state), `shared/config.mjs`, `shared/config.d.mts`, `hooks/lib/fields.ts`, `runtime/overlay/MusicPage.cs`, `runtime/overlay/AppHelpers.cs`, `runtime/overlay/App.cs`. Create `runtime/overlay/MusicCard.cs`. Delete `runtime/overlay/NowPlayingStrip.cs` (and every reference).

**Interfaces — Produces:**
- Helper row gains `art` (base64 JPEG) and `artHash` only when the picture changed for that session, read only when title/artist change plus one retry within 5 s if empty; thumbnail read capped at 3 s; never blocks the list line.
- `snapshot().now[i].artId: string | null` (short hash); `Music.art(id): { mime: 'image/jpeg', base64: string } | null` (memory only, only while Show is on and the grant held; the last picture per row).
- Route `GET /v1/music/art?id=<artId>` → `{ mime, base64 }` or 404; overlay-key only (`fromOverlay`) OR the runtime bearer token (the Hub's `mini.ts` uses the token): allowed for both, never listed in any hooks output. PC-only prefix already covers it.
- `config.music.cardHold: 'change' | 'always'` (default `'change'`), validated (`checkMusic`), normalized, synced, in `fields.ts` (label "Hold the card"), `CONFIG_VERSION` 8.
- `MusicCard : NoActivateForm` with `void Show(Dictionary<string,object> row, Image art, bool controls, Rectangle bot, Rectangle work, Palette p)`, `void Hide()`, `event Action<string> Pressed` ("previous"|"playpause"|"next"); about 320×96 per spec §3; art square left (note placeholder), bold title one line with ellipsis, muted artist, shape-drawn buttons; placed centred above the bot, sideways only to stay on screen, beside the bot when there is no room above (returns whether it is "raised" via `public bool Raised`).
- In `AppHelpers.cs`: a `CardState` (Hidden, Rising, Held, Tucking) with `void PlaceMusicCard()` called each `Tick` (replaces `PlaceMusicStrip`), the hold timing of spec §4 (`'change'`: up on start/title-or-artist change, 10 s, restart on button press; `'always'`: up while a session exists, tuck 10 s after it ends), hidden when Show off / grant off / bot hidden or asleep / control frame showing; while held, `player` must not start self-moves (use the existing mechanism that blocks idle moves, verify in MovePlayer.cs); a simple crab reaction for this task: right arm `one-up` + one-cell hop on rise via `PoseOverride`; the art image fetched via `/v1/music/art` on a background thread once per `artId` change, one in memory.
- Music page: two radio-style options "Hold the card: when a song starts or changes / all the time" under Show, posting `{music:{cardHold}}` via settings (not owner-gated).

- [ ] **Step 1:** Helper art + runtime art store/route/state + setting. Verify with the helper by hand (play a browser tab with a video/song that has artwork; confirm one `art` field appears once, ≤ 24 KB, and is not resent each second) and a practice run with a fake helper emitting a 60 KB `art` (dropped) and a 10 KB `art` (served by the route; absent from `/v1/state`).
- [ ] **Step 2:** `MusicCard` + `PlaceMusicCard` + Music page choice; remove `NowPlayingStrip` and its references (both capture arrays, avoid lists, `KeepClear`, `CleanupHelpers`). Overlay compile check `compiled`; a headless check on the compiled DLL that `MusicCard` lays out title/artist/art/buttons and picks "beside" when the bot is near the top.
- [ ] **Step 3:** Runtime suite, `claude plugin test .`, tsc, `claude plugin validate .` (counts unchanged except version-follow edits for CONFIG_VERSION). Report to the task-1 report file.

---

### Task 2: The crab's actions: hold, sing, swap, tuck, priorities (plugin overlay)

**Files:** Modify `runtime/overlay/Clawd.cs`, `runtime/overlay/Painter.cs` (`PoseOverride`), `runtime/overlay/AppHelpers.cs` (card state machine), `runtime/overlay/MusicCard.cs` (rise/drop animation offsets and order behind the bot), `runtime/overlay/MovePlayer.cs` only if needed to hold self-moves. Docs line in the plugin's crab description (Clawd.cs header).

**Interfaces — Consumes:** Task 1's `CardState`, `MusicCard`, `PlaceMusicCard`.
**Produces:**
- `PoseOverride` gains PC-only fields `bool LeftUp`, `bool Mic`, `int Mouth` (0 closed, 1 open) — drawn by `Clawd.Draw` only when set; `Clawd` draws a 2×1 dark mouth under the eyes (2×2 open) and a small pixel mic in the left hand raised near the mouth; a worn right-hand add-on is not drawn while `Arms == "one-up"` is set by the card (restored after).
- Card states extended: Rising (0.4 s eased, card rises from behind the head; landing one-cell hop), Held (right arm up; sway ±1 cell every ~1.6 s), Singing (while status `playing`: `LeftUp`+`Mic`, `Mouth` toggling in a fixed pattern a few times a second with short pauses, bigger sway; paused → mic down, mouth closed, card kept), Swapping (title/artist changed while held: old card drops one card height and goes behind the bot window, arms down + lean away + eyes glance, new card pulled up, ~1.2 s; a newer change during a swap restarts it with the newest; never queues), Tucking (~0.5 s, card slides down behind, arm lowers, mic away).
- Priorities per spec §5 and the "Calls" section: listening/working/question card/control frame → tuck at once; after they end, `'change'` shows once if a change was missed and a song plays, `'always'` returns; drag → card follows, no tuck; walking/standing → stops and holds where it is; sit/hang/peek/nap → wait until the move ends, then show if still playing; self-moves never start while holding. Non-Clawd looks: card with hop and lean only.

- [ ] **Step 1:** Implement; compile check `compiled`.
- [ ] **Step 2:** Headless check on the compiled DLL driving the card state machine with a fake clock through: start → rise → hold → sing; pause → mic down; 5 quick title changes → one swap ending on the newest; busy → tuck → busy ends → reappears ('change' with a missed change); Show off mid-swap → everything hidden and the pose cleared. Render a few crab frames (singing open/closed mouth, reach-back) to PNGs in the scratchpad and look at them; describe them in the report.
- [ ] **Step 3:** Runtime suite, plugin test, tsc (sanity). Report.

---

### Task 3: Phone art, the Hub tile art, Claude stripping, docs and release (hub + plugin)

**Files:** Phone: `android/app/src/main/java/app/minihub/phone/collect/MediaWatcher.kt`, `android/app/build.gradle.kts`. Hub: `core/src/connectors/mini.ts`, `core/src/api/routes/mini.ts`, `ui/src/app/queries.ts`, `ui/src/widgets/now-playing.tsx`, docs 07/08/10 and the Phase 5/6/7 plans (version renumbering). Plugin: `runtime/lib/music.mjs` (phone `art` passthrough with the 40 KB cap, art store for phone rows), `hooks/lib/hub.ts` (strip `art`/`data:image` in android media `hub_act` results), `README.md`, `.claude-plugin/plugin.json` (0.9.10). Report: `F:\mini-hub\docs\superpowers\reports\2026-12-10-mini-music-card.md`.

**Interfaces — Consumes:** Task 1's `artId` + `/v1/music/art`.
**Produces:**
- Phone `media_now` reply rows: optional `art` (base64 JPEG 96×96 ≤ 12 KB) for the playing row only, from `MediaMetadata.METADATA_KEY_ALBUM_ART` / `METADATA_KEY_ART` / `DISPLAY_ICON`; never in `media_control`/`media_play` replies.
- Runtime: phone rows get `artId` the same way; `/v1/music/art` serves them.
- Hub: `mini.ts` `read()` keeps `artId` (short string); a `MiniLink.musicArt(id)` fetching the runtime route with the token; person-only `GET /v1/mini/music/art?id=` returning the JPEG (or JSON `{mime, base64}`; the tile renders only `data:image/jpeg;base64,` built from it); tile shows a 56×56 rounded art square with a note placeholder per row.
- `hub_act` strips pictures from android media results.

- [ ] **Step 1:** Implement phone + hub + plugin passthrough/strip; `./gradlew test assembleRelease` (APK built, not installed), `npm run check`, `npx vitest run`, runtime suite, plugin test, tsc, validate.
- [ ] **Step 2:** Docs: README (card, modes, singing, privacy of pictures), docs 07/08, version renumbering, owner's report with a hand-test checklist and update steps (plugin update, hub installer rebuild, phone APK install) and an empty "Whole-build review" heading.
- [ ] **Step 3:** Report.
