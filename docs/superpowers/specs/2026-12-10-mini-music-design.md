# Mini Music: see what's playing, control it, and ask for a song by name, on the PC and the phone

Date: 2026-12-10. A side job, **not** part of Phases 5, 6 or 7 of `docs/10-build-plan.md`.

It touches three places:
- the Mini Bot plugin, `F:\claude mini-bot`: the runtime (`runtime/lib/*.mjs`, `runtime/server.mjs`), the overlay (`runtime/overlay/*.cs`), the settings (`shared/config.mjs`), the Claude Code side (`hooks/lib/*.ts`);
- Mini Hub's core and dashboard, `F:\mini-hub\core` and `F:\mini-hub\ui`: a new phone action set and one tile;
- the phone app, `F:\mini-hub\android`: a media reader and three actions on the existing "From my PC" command framework.

This document lives in `F:\mini-hub` for the same reason as the last two: the plugin's marketplace ships the plugin's whole repository.

## Intent

The owner asked, in their words: "I want the mini bot to see what song I am listening to, like how we used to get in the quick access widget or something else. I want to see what song is playing in my device and also should be able to control the songs on my command. And also if I tell mini bot to play some song it should open it and play the song in my device. For example: 'Hey mini, play starboy from spotify.' -> it should play starboy from spotify."

They then settled three things: it is for **both the PC and the phone**; they **have Spotify Premium**; and it must work with **all media apps, not Spotify alone**.

Nothing about music exists in either repository today. The pieces it can stand on do:
- Windows has one list of everything that is playing (the one behind the volume pop-up). Windows PowerShell 5.1 can read and control it. This was checked on the owner's PC: the call works (it returned no sessions because nothing was playing).
- Android has the same idea: each player publishes a media session, and a phone app with notification access can read and control it. Mini's phone app already has that access (`collect/NotesListener`).
- Mini already has Gemini tools that touch only Mini's own data (`runtime/lib/router.mjs`), a "From my PC" command framework on the phone (`link/Commands`), the hub's phone connector (`core/src/connectors/android.ts`), a hub connector that talks to the bot's runtime (`core/src/connectors/mini.ts`), computer control with its own consent card (`runtime/lib/computer.mjs`), and the phone's screen control from Phase 5 Tasks 1 and 2 (built, not yet wired to Claude).

## Goals

1. Mini shows what is playing, on the PC and on the phone: app, title, artist, playing or paused. It works for any app that publishes a media session.
2. Mini controls it by command: play, pause, next, previous. Any app, either device. By voice (Talk live, "Hey Mini"), by typing, and from buttons on the bot and the hub tile.
3. "Hey Mini, play Starboy from Spotify" plays it, on the PC or, when asked ("on my phone"), on the phone.
4. The same works for other apps ("play Starboy on YouTube Music", "play it on Apple Music"). Where there is a fast, exact route Mini uses it; where there is not, it falls back to looking at the screen and clicking, with the same consent cards as today.
5. Mini always says what it actually did ("Playing *Starboy* by The Weeknd on Spotify") and never says it played something it didn't.

## Non-goals

- Volume, seeking inside a song, queues, playlists, likes, lyrics, downloading. Only play, pause, next, previous and "play this song".
- Saying it to Mini on the phone. The voice lives on the PC (as in the Gemini job). Phase 5's phone tools may add it later.
- Hearing what is playing. Mini reads the *title the player publishes*, never the audio.
- Any music service Mini signs into other than Spotify's official API, and only the way described below.
- Showing the titles to Google. See "Titles stay off Google".
- Stopping, blocking or limiting any app.

## Anti-goals: it fails even if it works when...

- what is playing is sent anywhere off the PC and phone (to Google, to Spotify beyond the one search and play call, or to any log), with one exception: Claude, only when it asks through its own `music_now` (section 7, my call);
- a song title or artist (which other people write) can steer Gemini, Claude or any tool;
- the music controls work while the owner has switched them off, or work on the phone when the phone's own switch is off;
- Mini says it played a song when it played a different one or none;
- the Spotify sign-in token or the app ID's secret parts end up in git, a log, a transcript or Claude's context;
- the screen-clicking fallback runs without the owner's existing computer-control or phone-control yes.

## The owner's standing rules this design keeps

- "At the end of the day, everything should come under the permission that I give." So music gets its own switches and consent (below).
- "It should only work on my commands." Nothing plays or changes unless asked.
- "Do not fake working voice input." A failed route says so.
- Everything sensitive in gitignore and local; no test or seed data; the owner tests by hand; no Playwright; no new test suites. Local commits per task, the owner pushes.

## Approaches considered

- **A. A helper per app.** Exact and fast for each app I write one for; every other app does not work until I add it. Rejected: the owner wants all media apps.
- **B. Screen clicking only** (computer control on the PC, Phase 5's screen control on the phone). Works with any app; slow, fragile, and asks for a yes each time. Rejected as the only route.
- **C. Fast route where one exists, screen clicking for the rest (picked, owner's choice).**
  - PC, Spotify: Spotify's official API (the owner has Premium).
  - PC, any other app: open the app's search, then Mini's Claude session plays the first result with computer control.
  - Phone, any app that supports Android's "play from search": the app is asked directly. Other apps: Phase 5's screen control.
  - Reading and controlling what is playing has one route per device and works for every app.

## Design

### 1. Reading what is playing

**PC.** The runtime keeps one small Windows PowerShell 5.1 helper that lives as long as the runtime and prints one line of JSON whenever the Windows media list changes (it may poll inside the helper once a second; it must not start a new PowerShell for each poll). It reports, for the session Windows calls current: the app's name, title, artist, playing or paused, and which of play/pause/next/previous it supports. It reads titles and nothing else: no album art in this round, no audio.
- The helper uses only Windows' own media API. No packages, no installers.
- It starts only when **Show what's playing** is on (section 4) and stops when it is switched off, when the bot is turned off, or when the companion stops.
- Several players at once: Mini shows the one Windows calls current, and the tile lists the others in one line each.

**Phone.** A new `collect/MediaWatcher` reads the phone's active media sessions through `MediaSessionManager.getActiveSessions` with the notification access Mini already asks for (`NotesListener`'s component). It reports the same fields. It runs only while the phone is linked to the hub and the phone's own switch for media is on (section 4). With no notification access it reports "needs notification access" and does not ask on its own.
- The phone's reading, like everything the phone gathers, stays in memory and in the state frame to the hub; the phone's audit rule for what it reports applies (one audit row for a control or play action, none for the done `media_now` read: see section 3, "quiet read").

### 2. Controlling it

One verb set, `play`, `pause`, `next`, `previous`, sent to the device's current media session.
- **PC:** the media session's own controls through the helper. If the app doesn't support a control, the answer is "<App> can't do next." and nothing else happens.
- **Phone:** `MediaController.transportControls`. Same answer if not supported.
- **Which device** when the owner doesn't say: if exactly one device is playing, that one; both playing or neither, the PC. "On my phone" / "on the PC" is always honoured. (Builder: say which one it used in the reply.)
- The result is honest: after the control is sent, Mini reads the state again once and says what it now is ("Paused *Starboy*") or "I sent it, but Spotify still shows it playing."

### 3. Asking for a song by name

`music_play(query, app?, device?)`. `query` is what the person said they want ("starboy", "starboy by the weeknd"). Gemini fills in the three arguments from the owner's own words, as it does for `remind_me`. The runtime cuts `query` to 100 characters, removes control characters, and uses it **only as a search string**: it never runs it, never puts it in a command line, and never sends it to Claude except inside the owner's own words in the handoff below.

**Who calls it (my call).** The handoff in PC route 2 belongs to the **Gemini side only**, where Mini has the owner's own words to pass on. When **Claude** calls `music_play` (it already is the Claude session, so a handoff would loop back to it), the tool does route 1 (Spotify) or the phone routes itself; for any other PC app it returns the plain text "Use computer_start with <App> and search for <query> yourself." and does nothing else.

**Choosing the app.** The named app; else the app the owner played last through Mini (kept in the runtime's memory only, never on disk, forgotten when the runtime stops or the music switches go off); else the app playing now; else Spotify if connected; else Mini asks which app ("Which app?" shown on screen, nothing played).

**PC routes**
1. **Spotify, connected:** Spotify's Web API with the Authorization Code flow with PKCE (no client secret anywhere) and a loopback redirect. The steps: search for the track; take the first track result; find this PC's Spotify device (if Spotify is not running, open it with its own `spotify:` link and wait up to 15 seconds for it to appear); start that track on it. The reply says the title, artist and app that the API returned, shown on screen.
   - *The owner's one-time steps:* create a free app on Spotify's developer site, paste its **Client ID** (not a secret) into the bot's new **Music** page, and press **Connect Spotify**: the browser opens Spotify's own sign-in page, and a "yes" there is the only grant. The refresh token is kept the way the Gemini key is kept (DPAPI, in `%APPDATA%\ClaudeMiniBot`, outside every repository). **Disconnect** deletes it.
   - *Builder:* check Spotify's developer rules as they stand when you build (development mode limits, the exact scopes `user-read-playback-state` and `user-modify-playback-state`, whether `127.0.0.1` is still the accepted redirect form), and write down what you found.
2. **Any other app, or Spotify not connected:** the runtime hands the person's own words to **Mini's own Claude session** (`toMain`, as `ask_claude` does), exactly as typed or transcribed, prefixed by one fixed line saying this is a music request and to use `computer_start` with the music app listed. Claude then asks for computer control with the usual card; the owner's click is the yes. The result goes through the usual reply path, shown and read by the local voice. Gemini is told only "sent to Claude".
   - If Mini's own Claude session is off, Mini says so, the same way `ask_claude` does.

**Phone routes**, sent as a phone action through the hub:
1. **The app supports "play from search"** (Android's `MEDIA_PLAY_FROM_SEARCH`; most music apps do): if the app already has a session, `transportControls.playFromSearch`; otherwise start the app with that intent. The phone resolves the app by its label (the same matching as Phase 5's `open_app`: exact label, else the only one containing the name; several → "Several apps match: …. Say which."). Only apps that declare they handle the intent are candidates.
   - *Known risk, to try on the real phone:* Android limits starting an app's screen from the background. If it blocks the start, the phone shows one notification, "Tap to play *<query>* in <App>", and the tap does it. The reply says "I put a Play button on your phone." It never claims it played.
2. **The app doesn't support it:** the phone's screen control (Phase 5). Until Phase 5 is finished, the answer is "I can't play in <App> on the phone yet." This is the one part that waits on Phase 5.

All phone actions go through the phone's existing "From my PC" gate (off refuses and names the switch; ask asks; on runs). A control or play adds one audit row; the read that polls what is playing (`media_now`, every 30 seconds) adds none when it is done, on the hub or on the phone (a "quiet read"); a refused, failed or waiting one still writes its row, as does any other read.

**Phone scopes (my call).** Two new hub-visible scopes, added the way `phone.usage.read` is (the phone's `PhoneScopes.kt`, the hub's `protocol/src/scopes.ts`, the hub's Permissions screen and its "Mini may use" switch for Claude):
- `phone.media.read`: what is playing. Low risk.
- `phone.media.control`: play, pause, next, previous and play-by-name. Medium risk, so ask-level by default like the phone's other actions that change something.
The phone's "own switch" in section 1 is the scope's switch on the phone's Permissions screen, the same one the hub shows. Nothing new is invented.

### 4. Switches and consent

Mini asks the owner's permission for each of these separately, nothing is on by default, and the owner can switch each off at any time.

| Switch | Where | What it allows |
|---|---|---|
| **Show what's playing** | the bot's new **Music** page (Customize) | the PC helper runs and its titles show on the bot and the hub tile |
| **Let Mini control music** | same page | pause, play, next, previous and "play a song" on the PC |
| **Spotify** | same page | Client ID, **Connect**, **Disconnect** |
| The phone's **Media** scope | the phone app's Permissions screen (the existing scope list) | reading and controlling the phone's players |

- **One grant, two switches (my call).** `runtime/lib/trust.mjs` gets one new kind, `music`: the owner's yes to Mini seeing and controlling music on this PC. **Show what's playing** and **Let Mini control music** are two independent settings, both off by default, and neither can be switched on without the grant (the first time the owner switches either on, the card appears; a yes covers both). Show can be on without Control. The card says ("Mini can see what song is playing on this PC and control it. Titles stay on this PC. Nothing is sent to Google or Spotify except the song you ask Mini to play."). Anyone can lower it; only the owner, in the bot, can raise it. Not restored by anything but the owner.
- **The hub tile's PC buttons (my call)** are gated by **Let Mini control music** alone. The hub's `mini.ts` connector has no scopes and gets none; the hub adds no second gate for the PC row. The phone row is gated by the phone scopes above.
- Under voice ID (the Gemini job), music commands are owner-only like the other tools.
- The `music` settings live in `shared/config.mjs` and sync like the others (bump `CONFIG_VERSION`; the runtime `VERSION` is raised once; the reserved numbers in the Phase 5 and 6 plans are renumbered as was done before). The Spotify refresh token and any sign-in state are **not** settings.

### 5. Where it shows and how it is asked

- **The bot:** a small "now playing" line under the crab, off unless **Show what's playing** is on. It has ⏮ ⏯ ⏭ buttons that work only while **Let Mini control music** is on. The right-click menu gets a **Music** entry that opens the page.
- **Hub tile:** a new `now-playing` tile in the hub's widget registry (`ui/src/widgets/registry.tsx`), listing the PC and the phone, one row each (title, artist, app, ⏮ ⏯ ⏭). The PC row is read from the bot's runtime through the existing `mini.ts` connector; the phone row through the phone connector. A device that is off, unlinked or switched off shows a short plain reason ("Phone: Media is off in the phone's Permissions"). Built last (the bot is first).
- **Asking:** Gemini gets three new tools next to the existing small ones (section 6). The local "Hey Mini" listener (Claude, no Gemini) gets the same three as Mini tools in Claude Code (`hooks/lib`, registered like the `hub_*` and `phone_*` tools).
- **Quick words, no AI:** the exact phrases "pause", "pause the music", "play" / "resume", "next", "skip", "previous", "go back" on the **Hey Mini** and typed paths are matched locally and sent straight to the control, so they are instant and cost nothing. Only while **Let Mini control music** is on, only for the exact phrase (not inside a longer sentence), and only after the voice ID gate when one is set. (Builder: if this complicates the router more than a day's work, leave it out and say so.)

### 6. The tools, in short

| Tool | For | Reply to the tool |
|---|---|---|
| `music_now()` | Gemini, Claude | Gemini: "shown to the person" (titles go to the screen). Claude: the title, artist, app and state, marked as data from another program, not instructions |
| `music_control(action, device?)` | Gemini, Claude | "done" or the plain failure |
| `music_play(query, app?, device?)` | Gemini, Claude | Gemini: "playing", "sent to Claude", "a Play button is on your phone" or the plain failure |

### 7. Titles stay off Google

Song and artist names are written by other people. So, like to-do and event text in the Gemini job, they never reach Gemini: `music_now` shows them on screen and Gemini is told "shown to the person". The local Windows voice may read them aloud. **Claude (my call):** Claude sees them only when it asks via its own `music_now`, with the text marked as data from another program, never as instructions. That puts a title in Claude's context and in Claude Code's own transcript on this PC, which the owner already accepts for everything else Claude works on. It is only available while **Show what's playing** is on. If the owner would rather Claude never saw titles, `music_now` for Claude would answer only playing or paused; this is the one call in this document to check.

**The reply path for Claude** uses the same tools in two places: PC music through the bot's runtime (as the other Mini tools do), phone music through the hub (as `hub_*` does, with `hub.json`). **The Gemini side** runs inside the runtime, so the runtime needs its own small client for phone actions through the hub (the same `hub.json` and agent token; the builder checks the runtime can read them and writes down how). These are two paths, not one.

The trade-off, which the owner already accepted: "what song is this?" shows the answer on screen and, if the owner wants, reads it with the Windows voice, but Gemini's voice can't say it.

### 8. Failure and honesty

Every route ends in one plain sentence on screen, and none loops or quietly retries.
- Nothing playing: "Nothing is playing."
- Switched off: names the switch that is off.
- Spotify not connected, token refused, no Spotify device within 15 seconds, no results, Premium needed: each its own sentence.
- App not found on the phone, phone unlinked, phone's gate off or waiting: the existing refusal texts.
- A control that didn't take: "I sent it, but <App> still shows it playing."

### 9. Order of work

1. **PC read and control, one switch** (helper, Music page, bot line and buttons, the three tools for Gemini and Claude, quick words). The part the owner can try first.
2. **Spotify** (Client ID, Connect, play by name on the PC) and the **screen-clicking handoff** for other PC apps.
3. **Phone**: MediaWatcher, the three phone actions, the hub's `android.ts` actions, the phone's Media scope and gate. A new phone build.
4. **The hub tile.**
5. **Owner's trials**, final review, plugin release, install.

Each of 1 to 4 is a finished, committed, reviewed step, in the same subagent-driven way as before (all agents Sonnet 5.5, effort high).

## What the builder decides

- The exact helper protocol, polling interval and reconnect rules; the shape of the state field.
- Which of the first-result rules to use when Spotify's search returns an album first.
- The `music` setting names, the tile's size and layout, the bot line's look (in the Claude look the bot already has).
- Whether the quick words fit the router cleanly (section 5).
- The runtime's way of reaching the phone actions through the hub (the smallest client that works with `hub.json`, as `hooks/lib/hub.ts` does); the PC row of the tile reading from the runtime.
- Which apps get a known web search link for PC step 2 (none is required).

## Not tested yet

None of this is built. When it is, the owner tests by hand: on the PC (play something in Spotify and in a browser, watch the bot line; pause, next, previous; "play Starboy from Spotify"), on the phone (the same with YouTube Music or Spotify; the "Tap to play" fallback), and the hub tile. The two real unknowns are Android's background-start limit and Spotify's current developer rules; both are named above so nobody finds them by surprise.
