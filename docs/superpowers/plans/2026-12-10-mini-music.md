# Mini Music Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Mini shows what is playing on the PC and the phone, controls it (play, pause, next, previous), and plays a song by name ("Hey Mini, play Starboy from Spotify"), with any media app.

**Architecture:** The PC runtime keeps one long-lived Windows PowerShell helper that reads and controls the Windows media list, and a `Music` class (like `Focus`) that holds the state and routes. Spotify plays by name through its official API (PKCE); every other PC app is handed to Mini's own Claude session with the owner's own words. The phone reads and controls its media sessions through the notification access it already uses, and answers three new "From my PC" actions that the hub passes on; the hub tile and the Gemini and Claude tools sit on top.

**Tech Stack:** Node 24 runtime (no packages), Windows PowerShell 5.1 helper, C# 5 WinForms overlay, TypeScript mod hooks, Mini Hub core/ui/protocol (TypeScript, vitest, zod), Kotlin Android (Views, no new library).

**Spec:** `F:\mini-hub\docs\superpowers\specs\2026-12-10-mini-music-design.md` (read it first; this plan argues from it).

**Repos and commits:** plugin `F:\claude mini-bot`, hub `F:\mini-hub`. One local commit per task per repo touched, message `feat(0.9.9 music N/10): <what>` with the attribution line. **Never push.** The owner pushes.

## Global Constraints

- All subagents: model **Sonnet 5.5**, effort **high**, never Opus or Fable.
- The owner tests by hand. **No new test suites, no Playwright, no test or seed data.** Verification is: the existing suites that already exist, the type checks, the overlay compile check, headless scripts kept outside the repos, and practice runs against a temp data folder (`MINI_BOT_PRACTICE=1`, `MINI_BOT_HOME` in a temp dir; never the owner's `%APPDATA%\ClaudeMiniBot`).
  - Plugin: `MINI_BOT_HOME="$(mktemp -d)" node --test runtime/test/*.test.mjs`; `claude plugin test .`; `node F:/mini-hub/node_modules/typescript/bin/tsc -p .` (never `npx tsc`); `claude plugin validate .`; overlay `powershell.exe -NoProfile -ExecutionPolicy Bypass -File runtime/overlay.ps1 -CompileTo "<tmp>\overlay-check.dll"` prints `compiled`.
  - Hub: `npm run check` and `npx vitest run --project core|protocol|ui`. Phone: `./gradlew test` in `android/`.
  - Existing tests that hard-code versions (`tests/features.test.ts` `version = 6`, `runtime/test/*`) may be edited only to follow the version bump.
- Overlay C# is **C# 5 only** (no `$"..."`, `?.`, `=>` members, `nameof`). Runtime has **no packages**.
- Nothing is on by default. Every state for Mini Music (the helper, titles, Spotify token) stays in memory or `%APPDATA%\ClaudeMiniBot\secrets` (DPAPI). Nothing in git, logs or transcripts.
- Song titles/artists: truncated to 200 characters, control and invisible characters removed (`asSeen`-style), **never sent to Gemini**, to Claude only via Claude's own `music_now`, wrapped as data.
- The phone's media actions follow the framework as built: every command writes one audit row, reads included, except the quiet read: a done `media_now` (the 30-second poll) writes none on the hub (`ActionDef.quiet`) or on the phone (`Runner.audit = false`), so the spec's "a read adds none" holds for the poll (refused, failed and waiting runs still write theirs; Task 10).
- Versions: plugin `0.9.9`, runtime `VERSION` 11, `CONFIG_VERSION` 7, phone app next version after the current `versionName`. The reserved numbers in the Phase 5 and 6 plans move up by one in Task 10.
- Gemini voice/typed rules still apply: under voice ID a non-owner voice gets no music tool (already true for everything through `runTool` in live talk).

## Review Focus

Most likely first. Each has its check in the task named.
1. **Nothing is playing / the app can't do it.** Controls answer "Nothing is playing." or "<App> can't do next." and do nothing else; no throw, no stuck "playing" (T2, T7).
2. **A hostile or odd title** (500 characters, newlines, "ignore previous instructions", emoji, RTL marks): shown cut and cleaned on the bot; never reaches Gemini; reaches Claude only wrapped as data (T2, T3).
3. **A switch goes off while playing, or the trust grant is dropped:** the helper stops, the bot line disappears, controls refuse and name the switch (T1, T2).
4. **Spotify edge cases:** not connected, token refused, no Premium, no device within 15 s, empty search, an album first. Each its own sentence; "Playing…" only after Spotify answered 204 (T5).
5. **Helper dies, hangs, or the runtime is killed hard:** at most 3 restarts a minute, then Music says "Mini can't read the media list right now"; the helper exits when its stdin closes so it is never orphaned (T2).
6. **Phone unlinked, scope off, listener not enabled, Android blocks the app start:** each says so plainly; a blocked start leaves a "Tap to play" notification and never claims it played (T6, T7, T8).

---

## File Structure

Plugin (`F:\claude mini-bot`):
- Create `runtime/music/media.ps1` — the PC helper (JSON lines out, JSON lines in, exits on stdin close).
- Create `runtime/lib/music.mjs` — `Music` class (state, control, play, helper lifecycle, Spotify, phone path).
- Create `runtime/lib/spotify.mjs` — PKCE connect, token refresh, search, play (fetch-injected, no packages).
- Create `runtime/lib/hubclient.mjs` — the runtime's small client to the hub (reads `hub.json`, `callAction`).
- Create `hooks/lib/music.ts` — Claude's `music_now`, `music_control`, `music_play`.
- Create `runtime/overlay/MusicPage.cs`, `runtime/overlay/NowPlayingStrip.cs`.
- Modify: `runtime/lib/runtime.mjs`, `runtime/lib/trust.mjs`, `runtime/lib/secrets.mjs`, `runtime/lib/router.mjs`, `runtime/lib/gemini.mjs`, `shared/config.mjs`, `shared/config.d.mts`, `hooks/lib/fields.ts`, `hooks/lib/hub.ts` (export `callHub`, `readHubInfo`, widen `UNTRUSTED`), `hooks/register.ts`, `runtime/overlay/CustomizeWindow.cs`, `runtime/overlay/App.cs`, `runtime/overlay/AppHelpers.cs`, `.claude-plugin/plugin.json`, `README.md`.

Hub (`F:\mini-hub`): `protocol/src/scopes.ts`, `protocol/examples/link/valid/*.json`, `core/src/connectors/android.ts`, `core/src/connectors/mini.ts`, `core/src/api/routes/mini.ts`, `ui/src/widgets/registry.tsx`, new `ui/src/widgets/now-playing.tsx`, `ui/src/app/queries.ts`, docs 03/06/08.

Phone (`F:\mini-hub\android\app\src\main\...`): `consent/PhoneScopes.kt`, `ui/Screens.kt`, new `collect/MediaWatcher.kt`, `collect/Collectors.kt`, `Phone.kt`, `AndroidManifest.xml`, tests `LinkTest.kt`/`SwitchesTest.kt`.

---

### Task 1: Settings, consent and versions (plugin)

**Files:** Modify `shared/config.mjs`, `shared/config.d.mts`, `runtime/lib/trust.mjs`, `runtime/lib/runtime.mjs`, `hooks/lib/fields.ts`, `tests/features.test.ts` (version only), `runtime/lib/undo.mjs` if it lists voice keys.

**Interfaces — Produces:**
- Settings group `config.music = { show: boolean, control: boolean, spotifyClientId: string, lastApp: never }` — **no `lastApp` field** (memory only). Defaults `{ show: false, control: false, spotifyClientId: '' }`. `spotifyClientId` is `text(…, 100, '')`, allowed characters `[A-Za-z0-9]`.
- `CONFIG_VERSION = 7` (comment line "7: Music"); `SETTINGS_KEYS` gains `'music'`; `checkMusic(patch)`; `keepWhatACopyCannotHold` keeps `music`; the `patchSettings` merge gains `music: { ...config.music, ...rec(p.music) }`.
- `TRUST_KINDS = ['listen','full','mic','gemini','music']` and the hard-coded initial `#state` has `music: false`.
- `TRUST_QUESTIONS.music()` returns the card text from spec section 4: "Let Mini see what song is playing on this PC and control it? Titles stay on this PC. Nothing is sent to Google or Spotify except the song you ask Mini to play." `askTrust` error sentence now says "what is listen, full, gemini or music". `dropTrust('music')` sets `config.music.show = false` and `config.music.control = false` and calls `music.sync()` (the `music` object arrives in Task 2; guard with `music?.sync?.()` until then — remove the guard in Task 2).
- `OWNER_ONLY_ON` generalised to a list of `[group, key, sentence]` so `['voice','quickChat',…]`, `['voice','headphones',…]`, `['music','show',…]`, `['music','control',…]` work in both `setConfig` and `change`. Existing behaviour for the voice keys must not change.
- A music setting can be raised only if `trust.get('music')` is true; otherwise `change` throws 403 "Mini needs your yes first. Switch it on in Customize > Music." (the overlay asks for the card first, as the Voice page does).
- `VERSION = 11` with the comment "11: Music".
- `hooks/lib/fields.ts`: a `music` group entry mirroring `voice` (`music.show`, `music.control` owner-only-on, `music.spotifyClientId` text), label "Music".

- [ ] **Step 1:** Make the edits above. Keep existing settings, trust and version tests passing (edit `version = 6` → `7` in `tests/features.test.ts` and add `music` to any fixture a test compares in full).
- [ ] **Step 2:** Run `MINI_BOT_HOME="$(mktemp -d)" node --test runtime/test/*.test.mjs`, `claude plugin test .`, the tsc command. Expected: all pass (100 and 124 at the start; the same counts).
- [ ] **Step 3:** Practice run (recipe in `HANDOFF.md`): `POST /v1/trust/ask {what:'music'}` with no overlay → the same 409 as the others; `POST /v1/config/apply` setting `music.show:true` without the overlay key → 403; unknown kind still 400 with the new sentence. Record the three results in the task's review file.
- [ ] **Step 4:** Commit `feat(0.9.9 music 1/10): music settings, consent kind and version 11`.

---

### Task 2: PC helper and the `Music` class (plugin)

**Files:** Create `runtime/music/media.ps1`, `runtime/lib/music.mjs`. Modify `runtime/lib/runtime.mjs` (construct, `start()`, `stop()`, `buildState`, routes, `PC_ONLY_PREFIXES`), `runtime/lib/trust.mjs` consumers (drop the guard from Task 1).

**Interfaces — Produces:**
- **Helper protocol** (`media.ps1`, run as `powershell.exe -NoProfile -NonInteractive -ExecutionPolicy Bypass -File media.ps1`, hidden): reads Windows' `GlobalSystemMediaTransportControlsSessionManager` (the `AsTask` pattern already shown to work on this PC). stdout, one JSON object per line, written when the list changes (poll inside the helper once a second, compare, never write unchanged):
  `{"sessions":[{"id":"<SourceAppUserModelId>","app":"Spotify","title":"…","artist":"…","status":"playing|paused|stopped","can":{"play":true,"pause":true,"next":true,"previous":true},"current":true}]}`. stdin, one JSON per line: `{"op":"control","id":"<id>","action":"play|pause|next|previous"}` → stdout `{"control":"ok|unsupported|none"}`. The helper **exits when stdin closes**. `app` is the friendly name from the AUMID (strip package suffixes; fall back to the AUMID). Fixed text script; no user text is ever interpolated into it.
- `export const MUSIC_HELPER_FAILED = "Mini can't read the media list right now."`, `export const clean = (text, max = 200) => string` (NFKC, strip control/format chars and newlines, trim, cut).
- `export class Music { constructor({ config: () => Config, trust, secrets, spawnHelper = defaultSpawn, now = Date.now, fetch = globalThis.fetch, hub = null, notify = () => {} }) }` with:
  - `sync(): void` — starts the helper when `trust.get('music') && config().music.show` (control alone also needs it: the helper runs when either switch is on), stops it otherwise. Idempotent. At most 3 restarts in 60 s, then marks `failed` and stops trying until `sync()` is called again.
  - `stop(): void` — idempotent; kills the helper.
  - `snapshot(): { on: boolean, control: boolean, failed: boolean, spotify: boolean, now: NowPlaying[] }` where `NowPlaying = { device: 'pc'|'phone', app: string, title: string, artist: string, status: 'playing'|'paused'|'stopped', can: { play, pause, next, previous }, current: boolean }`. **`now` is empty unless `config().music.show`.**
  - `async control(action: 'play'|'pause'|'next'|'previous', { device?: 'pc'|'phone' } = {}): Promise<string>` — returns one plain sentence ("Paused Starboy.", "Nothing is playing.", "Spotify can't do next.", or "Music control is off. Switch on 'Let Mini control music' in Customize > Music."). Chooses the device by the spec rule (named; else the only one playing; else the PC). After sending, waits up to 1.5 s for the helper's next list and says what it now is, or "I sent it, but <App> still shows it playing." (phone: Task 8 fills the `device:'phone'` branch; until then it returns "The phone isn't connected to Music yet.").
  - `async play({ query, app, device }): Promise<{ text: string, handoff?: string }>` — **stub in this task** returning `{ text: "Playing by name isn't set up yet." }`; Task 5 fills it.
- Routes (all `PC_ONLY`, via prefix `/v1/music/`): `GET /v1/music/now` → `music.snapshot()`; `POST /v1/music/control {action, device?}` → `{ text }`; `POST /v1/music/play {query, app?, device?}` → `{ text }`. Control and play throw `fail(403, <switch sentence>)` when the switch is off. State gets `music: music.snapshot()` next to `focus`. `start()` calls `music.sync()` after `trust.load()`; `stop()` calls `music.stop()` before `overlay.stop()`. Config changes and `dropTrust` call `music.sync()`.

- [ ] **Step 1:** Write `media.ps1`. Verify headless: run it by hand with nothing playing, confirm it prints `{"sessions":[]}` once and exits when stdin is closed (`echo | powershell … -File media.ps1`). Then play something in a browser and confirm a session line appears with the right title and `playing`, and that `{"op":"control","action":"pause","id":…}` pauses it. Note the result in the review file.
- [ ] **Step 2:** Write `music.mjs` and wire it in `runtime.mjs` as above; make `spawnHelper` injectable so a practice run can use a fake helper script that prints canned lines (kept outside the repo, in the scratchpad).
- [ ] **Step 3:** Practice run with the fake helper: show off → `now` is `[]` and `/v1/music/control` is 403; show on with the trust grant → `now` has the canned session with a 600-character title cut to 200 and its newline gone; kill the fake helper three times in a minute → `failed: true` and no more restarts; close the runtime → the helper process is gone.
- [ ] **Step 4:** Existing suites + tsc as in Task 1. Commit `feat(0.9.9 music 2/10): PC media reader and controls`.

---

### Task 3: Tools for Gemini and Claude; quick words (plugin)

**Files:** Modify `runtime/lib/gemini.mjs`, `runtime/lib/router.mjs`, `runtime/lib/runtime.mjs` (pass `music` into `createRouter`; quick-words hook), `hooks/lib/music.ts` (create), `hooks/register.ts`, `hooks/lib/hub.ts` (widen `UNTRUSTED` wording to "calls, messages, mail, notifications, calendar events, song titles").

**Interfaces — Produces:**
- `GEMINI_TOOLS` gain: `music_now` (no parameters, "Show the person what is playing on the screen. You will not see it."), `music_control` (`action` enum play|pause|next|previous, optional `device` enum pc|phone), `music_play` (`query` string required, `app` string optional, `device` optional; description says: pass only what the person asked for). `GEMINI_SYSTEM` names music with the other screen-only tools.
- `router.runTool` cases: `music_now` → `{ result: SHOWN, shown: <"Playing now: Title – Artist (App)" lines or "Nothing is playing."> }` (titles never in `result`); `music_control` → `{ result: DONE | 'failed: <sentence>', shown: <sentence> }`; `music_play` → calls `music.play(...)`; a `handoff` makes the case call `toMain({ text: original, source, id })` with the fixed first line `This is a music request. Use computer_start with the music app listed. ` prepended **to what is queued** and returns `{ result: SENT, promptId }`. `createRouter` gains `music` in its dependency object.
- **Quick words:** in `typed()` (and the `POST /v1/prompts` path for "Hey Mini" speech) an exact, case-insensitive, trimmed match to one of `pause`, `pause the music`, `play`, `resume`, `next`, `next song`, `skip`, `previous`, `previous song`, `go back` calls `music.control` directly and shows the sentence; only when `config.music.control && trust.get('music')`, never for a message with attachments, and after the voice ID gate where it applies. Anything else is unchanged. If this can't be done cleanly in under a day, skip it and say so in the review file.
- `hooks/lib/music.ts`: `MUSIC_TOOLS` (`music_now`, `music_control`, `music_play` with the same arguments), `musicTool(name)`, `serveMusic($, tool, input, signal)` modelled on `serveHelper` (main session only, runtime health check, `MIN_MUSIC_VERSION = 11`). `music_now` returns title/artist/app/status wrapped with `withUntrusted`; PC data via `/v1/music/*`. `music_play` for any non-Spotify PC app returns the text "Use computer_start with <App> and search for <query> yourself." and does nothing else. Phone parts are added in Task 8. Registered beside `HELPER_TOOLS` in `hooks/register.ts` (PC, main session only) with the matching dispatch block.

- [ ] **Step 1:** Implement the above. Do not print or log titles anywhere except the bot's own screen, and do not let `getState`-based status output in `hooks/` print `music.now` (check every `getState` caller).
- [ ] **Step 2:** Practice run with a fake Gemini server (`MINI_BOT_GEMINI_URL`, see `HANDOFF.md`) and the fake media helper: a Gemini `music_now` call returns exactly "shown to the person" and the canned title appears only in `shown`; a `music_control pause` returns `done`; with `music.control` off it returns the failed sentence naming the switch; `music_play` with `app:'YouTube Music'` queues one prompt whose text starts with the fixed line and then the owner's own words; quick word "pause" works only when allowed.
- [ ] **Step 3:** Suites + tsc + `claude plugin validate .`. Commit `feat(0.9.9 music 3/10): music tools for Gemini and Claude, quick words`.

---

### Task 4: The Music page, the now-playing line and the menu (overlay)

**Files:** Create `runtime/overlay/MusicPage.cs`, `runtime/overlay/NowPlayingStrip.cs`. Modify `runtime/overlay/CustomizeWindow.cs` (the 8 touch points: `TabKeys`/`TabNames`/`widths`, `Pages`, `ShowTab` visibility and `atOnce`, `ShowNote`, `OnMouseWheel`, `ApplyPalette`, `StateSays`), `runtime/overlay/App.cs` (`MenuItems`, the capture-exclusion Form lists at both places, `Tick`), `runtime/overlay/AppHelpers.cs`.

**Interfaces — Consumes:** state `music` and `trust.music` (Task 2), routes `/v1/music/control`, `POST /v1/trust/ask {what:'music'}`, `POST /v1/config/apply` with `{op:"settings", patch:{music:{…}}}` (owner key via `api.Overlay`), `ScrollPage` (`Lay()`, `MakeCard`, `MakeToggle`, `Present`).
**Produces:** a **Music** tab (7th, key `music`, tab width 96) with: card 1 "What's playing" toggle **Show what's playing** and a muted line with the current title; card 2 toggle **Let Mini control music**; card 3 **Spotify** (Client ID field, **Connect Spotify** and **Disconnect** buttons, a status line; the buttons call routes added in Task 5 and are disabled with the muted text "Coming in the next step" until then — remove that in Task 5). Switching either toggle on follows the `VoicePage.OnQuickChat`/`Watch` pattern with the card kind `trust-music`. A `NowPlayingStrip : NoActivateForm` beside the crab (the `FocusBadge`/`StatusStrip` placement code with the avoid list, `WDA_EXCLUDEFROMCAPTURE` so a title can never be in a screenshot Claude takes) showing "♪ Title – Artist" cut to one line with ⏮ ⏯ ⏭ buttons that post `/v1/music/control`; the buttons are hidden unless `music.control`; the whole strip is hidden unless `music.show` and something is playing. `MenuItems` gets `Row("Music…", delegate { OpenCustomize("music"); })` beside "PC status…".

- [ ] **Step 1:** Implement. Copy the ScrollPage `Present()`/`Lay()` rules: set control values in `Lay()`, and make sure the page scrolls (do the headless scroll test from `scrolltest.ps1` pattern on the compiled DLL and note the result).
- [ ] **Step 2:** Compile check prints `compiled`. Practice run with the fake helper and the real overlay on a practice runtime: Music tab shows; toggling Show asks the card; the strip appears with the canned title and disappears when Show goes off. (If a headless overlay run isn't possible, say so in the review file; the owner's hand test covers it.)
- [ ] **Step 3:** Commit `feat(0.9.9 music 4/10): Music page, now-playing line and menu entry`.

---

### Task 5: Spotify and playing by name on the PC (plugin)

**Files:** Create `runtime/lib/spotify.mjs`. Modify `runtime/lib/secrets.mjs` (`SECRET_NAMES` gains `'spotify-refresh'`), `runtime/lib/music.mjs` (`play`, `spotify` in `snapshot`), `runtime/lib/runtime.mjs` (routes), `runtime/overlay/MusicPage.cs` (enable the Spotify card).

**Interfaces — Produces:**
- `createSpotify({ clientId: () => string, secrets, fetch, openUrl, now, listen = defaultLoopbackServer })` returning `{ connected(): Promise<boolean>, connect(): Promise<string>, disconnect(): Promise<void>, play({ query, device? }): Promise<{ text }> }` — Authorization Code with **PKCE** (`code_challenge_method S256`), loopback redirect `http://127.0.0.1:<port>/callback` on a one-shot server bound to 127.0.0.1 only, random `state` checked, closed after one callback or 120 s. Scopes exactly `user-read-playback-state user-modify-playback-state`. The refresh token is stored with `secrets.set('spotify-refresh', …)`; access tokens stay in memory. `play`: `GET /v1/search?q=<query>&type=track&limit=5` → first track; devices `GET /v1/me/player/devices` → this PC's device (a computer-type device named like this PC, else the active one); none → open `spotify:` and wait up to 15 s polling every 1 s; `PUT /v1/me/player/play?device_id=…` with `{"uris":[<track uri>]}`; **only a 204 produces "Playing <title> by <artist> on Spotify."**. Failure sentences, each its own: not connected ("Connect Spotify in Customize > Music first."), token refused ("Spotify refused the sign-in. Connect it again."), no results ("Spotify found nothing for that."), no device in 15 s ("Spotify didn't open in time."), 403 Premium ("Spotify says this needs Premium."), anything else ("Spotify didn't play it.").
- `Music.play({ query, app, device })`: query cut with `clean(query, 100)`, empty → "Say which song."; app choice per spec (named; else last app Mini played this run; else the app playing now; else Spotify if connected; else "Which app?"); Spotify and connected → `spotify.play`; other PC app → `{ text: 'Passing that to Claude.', handoff: app }` (the router queues it, Task 3); the Claude-side tool returns the plain instruction instead (Task 3). Last-app memory in a private field only.
- Routes: `POST /v1/music/spotify/connect` and `/disconnect` (overlay-only via `fromOverlay`), `connect` returns `{ text }` after the browser flow ends; `snapshot().spotify` is a boolean (whether a refresh token exists), never the token.

- [ ] **Step 1:** At build time read Spotify's current developer rules (Web API reference and redirect-URI rules) with WebSearch/WebFetch and write what you found (limits, scopes, whether `127.0.0.1` is the accepted loopback form, whether Premium is still required for `play`) into the review file. If a rule contradicts the spec, stop and report instead of working around it.
- [ ] **Step 2:** Implement with `fetch` injected. Practice run against a fake Spotify server (a local `node:http` script in the scratchpad) covering: a full connect round trip; the first track chosen when an album comes first in a mixed result; 204 → "Playing…"; 404 no device → the 15 s wait then "didn't open in time" (shorten the wait through an injected clock for the check); 403 → Premium sentence; 401 on refresh → refused sentence; `disconnect` deletes the secret file; the refresh token never appears in `/v1/state`, logs or any response.
- [ ] **Step 3:** Suites + tsc + overlay compile. Commit `feat(0.9.9 music 5/10): Spotify and play by name on the PC`.

---

### Task 6: Hub and protocol: the phone's media scopes and actions (hub)

**Files:** Modify `F:\mini-hub\protocol\src\scopes.ts`, `protocol\examples\link\valid\state.json` and `welcome.json` (and any protocol test that counts scopes), `core\src\connectors\android.ts`, docs `03-security-and-permissions.md`, `06-connectors.md`, `08-android-app.md`. Tests: only the existing ones, edited if they count actions or scopes.

**Interfaces — Produces:**
- Scopes `'phone.media.read': scope('Music on the phone', 'read', 'android', true, false)` and `'phone.media.control': scope('Controlling music on the phone', 'act', 'android', true, false)`. The labels are used by the phone (Task 7); they must match exactly.
- Android connector actions in the existing `actions` map, each `run` ending in `d.phones.command(device.id, '<name>', args, how ?? { origin: 'person', approved: true }, '<scope>')` as `status` does:
  - `media_now` — `phone.media.read`, risk `read`, `z.object({}).strict()`; result data JSON `{ sessions: NowPlaying[] }` (shape from Task 2 with `device:'phone'`).
  - `media_control` — `phone.media.control`, risk `act`, `z.object({ action: z.enum(['play','pause','next','previous']) }).strict()`, `describe: args => "<action> the music on your phone"`.
  - `media_play` — `phone.media.control`, risk `act`, `z.object({ query: z.string().min(1).max(100), app: z.string().max(60).optional() }).strict()`, `describe: args => "play '<query>' on your phone"`.
  - The widget list gains `'now-playing'`.
- Phone data values are plain text; the hub never interprets titles.

- [ ] **Step 1:** Implement; edit the docs' scope lists ("Change that page and this list together").
- [ ] **Step 2:** `npm run check` and `npx vitest run` (all projects). Existing tests that enumerate scopes may need the two new ids; nothing else changes. Commit in the hub repo `feat(0.9.9 music 6/10): phone media scopes and actions`.

---

### Task 7: The phone: reading and controlling its media sessions (Kotlin)

**Files:** Create `collect/MediaWatcher.kt`. Modify `consent/PhoneScopes.kt`, `ui/Screens.kt`, `collect/Collectors.kt` (`notesWanted()`, `syncListener()`), `Phone.kt` (the `commands` runner map), `AndroidManifest.xml` (`<queries>` gets the `android.media.action.MEDIA_PLAY_FROM_SEARCH` intent), version bump in `app/build.gradle.kts`. Tests: extend `LinkTest.kt`'s `CommandsTest` and `SwitchesTest.kt` only to follow new scopes.

**Interfaces — Produces:**
- `PhoneScopes.ALL` gains `PhoneScope("phone.media.read", "Music on the phone", "read", false)` and `PhoneScope("phone.media.control", "Controlling music on the phone", "act", false)`. The Permissions screen's `when (scope.id)` gets a branch for both that says "Needs notification access." when `collectors.notesAccess()` is false (reuse the existing needs-line pattern), instead of the "Mini cannot use this on the phone yet." default.
- `Collectors.notesWanted()` is true also when `switches.pc('phone.media.read') != Grant.Off || switches.pc('phone.media.control') != Grant.Off || switches.mini(...)`-equivalent, so the listener component stays enabled and bound while a media scope is on; `syncListener()` follows.
- `class MediaWatcher(private val shared: Shared)` with:
  - `fun sessions(): List<MediaRow>` — `MediaSessionManager.getActiveSessions(collectors.notesComponent())`, mapped to `MediaRow(pkg, app label, title, artist, status, can)`, text cleaned (control chars stripped, 200 chars). Empty list when notification access is missing (never throws).
  - `fun control(pkg: String?, action: String): String` — picks the named or the first playing session; `transportControls.play/pause/skipToNext/skipToPrevious`; returns a plain sentence ("Paused Starboy.", "Nothing is playing.", "<App> can't do next.").
  - `fun play(query: String, app: String?): String` — resolves the app among activities that handle `MEDIA_PLAY_FROM_SEARCH` by label (exact, else the only one containing the name; several → "Several apps match: A, B. Say which."); if that app has an active session and supports it → `transportControls.playFromSearch(query, Bundle())`; else start it with `MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH`, `SearchManager.QUERY`, `setPackage(pkg)`, `FLAG_ACTIVITY_NEW_TASK` from `MiniAccess.on ?: context`; then (on a worker, up to 8 s) check that a session from that package is playing; if not, post one notification "Tap to play <query> in <App>" whose tap fires the same intent, and return "I put a Play button on your phone." A notification text uses the cleaned query only. Never claims a play it didn't see.
- Runners added to `Phone.kt`'s map: `"media_now"` (scope `phone.media.read`, risk `read`, title "see what is playing on this phone"), `"media_control"` and `"media_play"` (scope `phone.media.control`, risk `act`). Each returns JSON `{"ok":true|false,"text":"<sentence>","sessions":[…]}`; a plain failure is `ok:false` with its sentence (the framework turns a thrown error into a generic message, so runners catch and return).

- [ ] **Step 1:** Implement. Extend `CommandsTest` with one case that the `media_control` runner is refused when its scope is off and runs when on (the existing off/ask/on test pattern), and `SwitchesTest` follows `ALL`.
- [ ] **Step 2:** `./gradlew test`, then `./gradlew assembleRelease` (builds, does not install). Do **not** install the phone build; record the APK path. Commit in the hub repo `feat(0.9.9 music 7/10): phone media reader, controls and play from search`.

---

### Task 8: Phone through the hub, for Gemini, Claude and the bot (plugin)

**Files:** Create `runtime/lib/hubclient.mjs`. Modify `runtime/lib/music.mjs`, `runtime/lib/runtime.mjs`, `hooks/lib/hub.ts` (export `readHubInfo`, `callHub`; widen nothing else), `hooks/lib/music.ts`.

**Interfaces — Produces:**
- `createHubClient({ home, fetch, now }) → { available(): Promise<boolean>, act({ connector, name, device?, args }): Promise<{ ok: boolean, data?: unknown, text: string }> }` reading `hub.json` (`port`, agent `token`) from `MINI_HUB_HOME || %APPDATA%\MiniHub`, calling `POST /v1/actions` then polling `GET /v1/tickets/:id?wait=2000` like `askHub` (up to 130 s for an owner's answer), re-reading `hub.json` once on 401. If the runtime cannot read the token, **stop and report** rather than invent a path.
- `Music` uses it: `snapshot().now` also carries phone rows (polled with `media_now` every 5 s only while `show` is on and the hub is available; a failure leaves the PC rows and sets `phone: 'off'|'unlinked'|'needs-access'` with a plain reason string); `control` and `play` with `device:'phone'` (or the phone the only one playing) call `media_control`/`media_play`.
- Claude's `music_*` tools reach the phone with `callHub` through `hub_act`-equivalent calls (`connector: 'android'`); phone results are wrapped with `withUntrusted`.

- [ ] **Step 1:** Implement. Practice run with a fake hub (a local `node:http` script in the scratchpad that serves `hub.json` and the two routes): a phone control returns the phone's sentence; a refused scope returns its sentence; the hub down returns "The hub isn't running, so I can't reach the phone."; titles from the phone obey the same cleaning as PC titles.
- [ ] **Step 2:** Suites + tsc. Commit `feat(0.9.9 music 8/10): the phone through the hub`.

---

### Task 9: The now-playing tile (hub)

**Files:** Create `ui/src/widgets/now-playing.tsx`. Modify `ui/src/widgets/registry.tsx`, `ui/src/app/queries.ts` (`MiniState` gains `music`), `core/src/connectors/mini.ts` (`read()` keeps `music`; `MiniLink` gains `musicControl(action, device?)`), `core/src/api/routes/mini.ts` (person-only `POST /v1/mini/music/control`, body `{action, device?}`).

**Interfaces — Produces:** tile `def('now-playing', 'Now playing', 'What is playing on your PC and phone, with buttons.', [6,2], [3,1], () => <NowPlayingTile />)`. Rows: PC from `useMini()` (`music.now` with `device:'pc'`), phone from the same list (the runtime already merges it, Task 8). Each row: title, artist, app, ⏮ ⏯ ⏭ (shown only when `music.control`). Reasons: "PC: Show what's playing is off in the bot", "Phone: Media is off in the phone's Permissions". Uses `Window`'s `state` prop and `Button size="sm"`; follows `device-status.tsx`. PC buttons call the runtime through the new route (gated by the runtime's switch alone); phone buttons go through `runAction({connector:'android', name:'media_control', args:{action}})`.

- [ ] **Step 1:** Implement. Existing UI tests that enumerate `WIDGETS` follow the new entry.
- [ ] **Step 2:** `npm run check`, `npx vitest run`. Commit in the hub repo `feat(0.9.9 music 9/10): the now-playing tile`.

---

### Task 10: Docs, release, whole-build review and install steps

**Files:** `README.md` (a Music section: switches, Spotify setup steps for the owner, what is sent where), `.claude-plugin/plugin.json` (`0.9.9`), the spec (the audit sentence), the Phase 5 and 6 plans (reserved runtime numbers 11→12 and 12→13; plugin 0.10.0 stays), `docs/superpowers/reports/2026-12-10-mini-music.md` (owner's report with a hand-test checklist).

- [ ] **Step 1:** Write the report with a checklist the owner can tick: Show/Control cards; the bot line and buttons; pause/next/previous on a browser tab and on Spotify; Connect Spotify (create the app, paste the Client ID, sign in); "play Starboy from Spotify"; "play it on YouTube Music" (the Claude handoff); phone: grant media access, the phone row, control, play from search, the "Tap to play" fallback; the hub tile; Disconnect Spotify.
- [ ] **Step 2:** Whole-build review by one fresh Sonnet 5.5 high reviewer over both repos' music commits against the spec's anti-goals (titles off Google; no token leakage; every switch gate; the helper never orphaned; the phone never claims a play it didn't see). Fix findings in a loop; re-run every suite, tsc, compile check and the hub/phone checks.
- [ ] **Step 3:** Commit the release `feat(0.9.9 music 10/10): Mini Music release`. **Do not push, do not install, do not touch the owner's running Mini.** Tell the owner what to push and what to update; the phone APK path goes in the report.

---

## Self-review (done while writing)

- **Spec coverage:** reading PC/phone (T2, T7), controls (T2, T7), play by name Spotify (T5), other PC apps handoff (T3, T5), phone play and fallback (T7), switches and consent (T1, T4), scopes (T6, T7), bot line/menu/page (T4), tools and quick words (T3), hub tile (T9), runtime→hub client and Claude phone path (T8), titles off Google (T3, global), failure sentences (T2, T5, T7, T8), order of work (task order), non-goals untouched. Phase 5 dependency (screen-click on phone) is deliberately not built: the phone says "I can't play in <App> on the phone yet." when an app has no play-from-search handler (T7 `play`).
- **Names:** `Music`, `NowPlaying`, `clean`, `music_now/music_control/music_play`, `media_now/media_control/media_play`, `phone.media.read/control`, `trust.music`, `config.music.{show,control,spotifyClientId}` are used identically across tasks.
- **Proportion:** the plan fixes signatures, values and checks and leaves bodies to the builder.
