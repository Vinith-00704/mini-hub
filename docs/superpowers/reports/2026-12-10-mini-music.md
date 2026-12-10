# Mini Music: report for the owner

Date: 2026-12-10. Mini Bot plugin 0.9.9, runtime version 11, settings version 7, phone app 0.5.3 (versionCode 8), Mini Hub 0.1.0 (core and dashboard changed, no version change; **the installer has NOT been rebuilt**: see "Update steps"). Design: `docs/superpowers/specs/2026-12-10-mini-music-design.md`. Plan: `docs/superpowers/plans/2026-12-10-mini-music.md`.

Short version: everything in the plan is built and committed locally in both repositories, task by task, each reviewed by a separate reviewer. **Nothing is pushed, nothing is installed, and nothing was run on a real phone, against real Spotify or on your screen with a real player.** Your hand test is the first real run of every music part. **Nothing hub-side works until you rebuild and run the Mini Hub installer** (the Now playing tile, the phone's music scopes and actions, the quiet read): the Mini Hub you have installed is the old one. The phone app was built (not installed): the APK path is under "Update steps".

## What was built

Plugin repository (`F:\claude mini-bot`) unless it says hub or phone.

| # | What | Commit |
|---|---|---|
| 1 | The `music` settings (Show, Control, Spotify Client ID), the `music` consent kind, runtime version 11, settings version 7 | plugin `64ac68b` |
| 2 | PC media reader and controls: a small PowerShell helper reads the Windows media list (the volume pop-up's list), and sends play, pause, next, previous | plugin `c9c3c0d` |
| 3 | The tools `music_now`, `music_control`, `music_play` for Gemini and Claude, and the quick words | plugin `83d4cf1` |
| 4 | The Music page in Customize, the now-playing line under the crab with its three buttons, the menu entry **Music…** | plugin `06f6d00` |
| 5 | Spotify (sign-in with PKCE, no secret), play a song by name on the PC, the hand-off to Claude for other PC apps | plugin `65afe4b` |
| 6 | The phone's two scopes and its three actions in the hub (`media_now`, `media_control`, `media_play`) | hub `006b778` |
| 7 | The phone app: the media reader, the controls, play from search, the Play-button notification | hub `acb969f` (phone app 0.5.3) |
| 8 | The phone through the hub: the PC's runtime reaches the phone, and Claude's phone path | plugin `731c6f9` |
| 9 | The hub's **Now playing** tile | hub `e0b0d6a` |
| 10 | Final fixes, docs, release 0.9.9, this report | not committed yet (the controller commits it) |

Hub design and plan commit: `f6d59e4`.

### Task 10's fixes (all small, from the reviews)

- **Quiet read.** The phone is asked what it plays every 30 seconds. A done `media_now` now writes **no** audit row on the hub and none on the phone (this restores the design's line "a read adds none" for the poll). A control, a song, and any refused, failed or waiting run still write theirs. Every other read (like `status`) is unchanged.
- **Spotify sign-in.** A stray hit on the sign-in address with the wrong `state` no longer uses up the one answer: it gets a 404 and Mini keeps waiting (still 2 minutes at most, still one use for the right answer). The connections are now closed after the page has gone out.
- **Hub approval card for "play a song on your phone"** now shows an ellipsis when the song was cut at 60 characters, names the app when one is given (" in Spotify"), and strips blank-looking characters (any space separator but a normal one, the braille blank and the Hangul filler), cutting by whole characters.
- **The tile** says "Waiting for you on the phone." when the phone's "From my PC" list is set to ask and a press is waiting (instead of "Not finished after 30 seconds."), picks the phone from its own row when two phones hold the grant, says "PC: Let Mini control music is off." when the PC row shows but control is off, and an unknown phone state reads as "no hub" (quiet), not "off".
- **The Music page's line** is marked "PC: ..." when only the PC plays (it was unmarked).
- **Claude's `music_now`**: a helper failure now comes back as a failure, not as "done".
- **A comment** in `runtime/lib/music.mjs` now says honestly that a PC success's `safe` sentence may hold a song title and must never be sent to Gemini on success.

### The final fix wave (after the whole-build review)

- **Claude through `hub_act`:** what a phone's music actions give back (`media_now`, `media_control`, `media_play`) is now marked as information from another program, like mail, so a song title can never read as an instruction.
- **No log flood by default.** With Show on and the phone not reachable or not allowed (the default), the PC asked the hub every 30 seconds and the hub logged a refusal each time. Now, after any refusal or failure at the hub the PC asks again only after 5 minutes, or at once when you change a music switch or the music yes. (Not finding the hub at all writes no log line and is still checked every 30 seconds.)
- **Phone set to Ask:** the PC no longer waits out the phone's question to you and does not repeat it every 30 seconds. It shows "Phone: set Music on the phone to On (not Ask) for the PC to read it." and tries again in 5 minutes. **Use On, not Ask, for the two music rows**, in Mini Hub's "Mini may use" and in the phone's "From my PC".
- The phone's own "stopped" now says "Mini is stopped on the phone."; a Play-button answer reaches Gemini as "a Play button is on your phone" (no title); Claude's `music_control` tool says the device defaults to the one that is playing; a late settings change can no longer restart the music helper while the bot is shutting down; the Spotify card on the Music page and the README warn that port 8898 must be free.

## Where things are

- **Right-click the bot > Music…**, or **Customize > Music**: the two switches, what is playing now, the Spotify card (Client ID, **Connect Spotify**, **Disconnect**).
- **Under the crab:** the PC's now-playing line "♪ Title – Artist" with ⏮ ⏯ ⏭ (only while Show is on; the buttons only while Control is on). It shows the PC only; the phone's player appears on the Music page's line ("PC: ..." / "Phone: ...") and on the hub tile.
- **Mini Hub > Home tile "Now playing":** one row for the PC, one for the phone, buttons under the same rules.
- **Mini Hub > Permissions:** "Music on the phone" (read) and "Controlling music on the phone" (act): "Mini may use" must be On for both.
- **Phone app > Permissions:** the same two rows; the switch that matters is **From my PC** (set it On).
- **README.md > Music:** the owner's guide, with the Spotify steps.
- **Quick words** (typed in the bot, or "Hey Mini ..."; the whole sentence only): `pause`, `pause the music`, `play`, `resume`, `next`, `next song`, `skip`, `previous`, `previous song`, `go back`.

## Decisions taken (R1 to R6)

1. **R1:** `Music.play()` is routed in Task 3 (app choice, empty query, hand-off); Task 5 only added the Spotify call.
2. **R2:** no test cases were added anywhere (your rule); existing tests were edited only to follow version lists.
3. **R4:** the phone build is 0.5.3 (versionCode 8). Phase 5's reserved phone build moved to versionCode 9 (name 0.6.0 stays), Phase 7's to 10; the reserved runtime numbers moved to 12 (Phase 5) and 13 (Phase 6). The plugin's reserved 0.10.0 and 0.11.0 stay. The edits are in the plans and in `docs/10-build-plan.md`.
4. **R5:** the phone is asked every 30 seconds (not 5), and the poll is a quiet read (above). After a refusal or failure at the hub it is asked again only after 5 minutes (or when you change a music switch); the hub's own grant changing is not noticed by the PC, so after you switch "Mini may use" on in Mini Hub, toggle a music switch in the bot (or wait up to 5 minutes).
5. **R6:** the bot's line stays on the PC's player; the phone's rows are listed after it.
6. Song titles and artists are other people's text: cleaned (no control or invisible characters, 200 characters), shown on your screen only, **never sent to Google's Gemini**; Claude sees them only through its own `music_now`, marked as data.

## What is NOT verified

Be clear that these were read, or run against fakes:

- **A real phone.** The media reader, the three phone actions, play from search, the Play-button notification, the Permissions rows: unit tests and a build only. Nothing was installed on your phone.
- **Android's background-start limit.** Android may stop an app starting another app's screen from the background. The design handles it (the Play button), but whether it triggers on your phone and Android version is unknown until you try.
- **Real Spotify.** Spotify's rules were read on 2026-12-10: HTTPS redirects only, except the loopback address `http://127.0.0.1:<port>/callback` (`localhost` is not allowed); search returns at most 10 results (Mini asks for 5); playing a song needs Premium; a development-mode app may only be used by listed people. The whole sign-in and play flow was run against a fake Spotify server on this PC. The first real **Connect** is the true test. Spotify's March, May and July 2026 changelog entries could not be read.
- **The bot on screen.** The Music page, the line, the buttons, the menu row and the card round trip were drawn and compiled but not clicked and watched.
- **A real media list with real apps.** The PC helper was run against fakes and an empty list; Windows returned no sessions when nothing played.
- **Titles on the owner's screen only.** That rule is checked by reading the code and by practice runs against a fake Gemini; no real Gemini call was made in this job.
- **The hub tile** was checked against fake data in a browser and by the type checks; the owner's rule is that nothing was added as a test file.
- **Hey Mini quick words have no voice-ID gate** (that path has none); typed and Hey Mini are treated as you.

## Known small problems

From the reviews (details in `.superpowers/sdd/2026-12-10-mini-music/`):

- If a hung PowerShell helper never answers, there is no heartbeat; a control times out after 3 seconds and the helper is restarted (three exits in a minute stop it until you change a setting).
- The hub has no cancel for an abandoned phone control: if you approve it later, it can still run.
- Same-title play on the phone always ends in the Play button.
- Closing Customize while a card is pending loses that pending ask (as on the Voice page).
- The Windows Edge player shows as `MSEdge`.
- Claude's hook cannot hang up a wait; it is bounded at 230 seconds.
- The phone shows its "Mini on this phone" row for the media scopes too (cosmetic).
- Two phones paired: control and the poll ask you to say which; the tile cannot tell whose row is whose, so it shows no phone row then.

## Update steps

**Which repository to push.** Both: the plugin (`F:\claude mini-bot`, plugin 0.9.9) and Mini Hub (`F:\mini-hub`). Nothing here pushes for you.

**The PC, plugin:** after the push, `claude plugin marketplace update claude-mini-bot`, then `claude plugin update mini-bot`, then `/mini-bot stop` and `/mini-bot start` (runtime 11).

**The PC, Mini Hub:** rebuild the installer from `F:\mini-hub` with `npm run build:shell` (it builds the dashboard, bundles the core and runs Tauri), then run `shell\src-tauri\target\release\bundle\nsis\Mini Hub_0.1.0_x64-setup.exe` over the old one. The installer there now is the old build: the tile, the phone's music scopes and actions and the quiet read exist only after this rebuild, and nothing was rebuilt or installed for you.

**The phone:** install the APK by hand (it was built, **not** installed): `F:\mini-hub\android\app\build\outputs\apk\release\app-release.apk` (0.5.3, versionCode 8), with `adb install -r` or by copying it to the phone. Then open the Mini app once, give it **notification access** (the same Android setting that Mini's notification reading already uses), and set **From my PC** to On for the two music rows in Permissions (and "Mini may use" to On in Mini Hub > Permissions).

## Your checklist

Use your own Spotify and your own phone. Each step says what you should see. If a step shows something different, stop and tell me which step.

**PC, the switches**

1. Open **Customize > Music**. Both switches are off. Press **Show what's playing**: a card asks (plain words, nothing goes to Google). Say yes (your own click). Show is on.
2. Play a song in a browser tab (YouTube or anything). Under the crab: "♪ Title – Artist". The Music page shows its own line ("Now playing: ...") for the same song.
3. Switch **Let Mini control music** on (no second card: the one yes covers both). The three buttons under the crab work.
4. On the browser tab: **pause**, **play**, **next**, **previous** from the buttons. Each time the bot's line changes, or says "I sent it, but ... still shows ..." when the page does not take it.
5. The same four with Spotify's desktop app playing.
6. Say "Hey Mini, pause" and type `pause`, `resume`, `skip`, `go back`: each works at once. Type "pause the timer": it goes to Claude, not to the music.
7. Switch Control off: the buttons go; "pause" is not a quick word any more.

**PC, Spotify**

8. On developer.spotify.com/dashboard, create an app. Add the Redirect URI `http://127.0.0.1:8898/callback` exactly. Copy the Client ID.
9. Paste it in Customize > Music > Client ID and press **Connect Spotify**. The browser opens Spotify's sign-in; say yes; the Music page says "Spotify is connected." You need Premium. If Spotify refuses the sign-in, check that nothing else holds port 8898 and that the Redirect URI is exactly as above.
10. Say "Hey Mini, play Starboy on Spotify" (name the app: with none named Mini uses Spotify only if it is connected and nothing else was used before). Spotify opens if it was closed and the song starts; the bot says what it played, on screen only. Gemini is told only "playing", never the title.
11. Say "Hey Mini, play it on YouTube Music" (or another app): the bot passes it to Claude and a computer-control card appears; your click on it is the yes. Nothing moves before it.
12. Press **Disconnect**: the page says it is disconnected. "Play Starboy from Spotify" now says to connect first.

**The phone**

13. Install the new phone app (above). Give the Mini app notification access.
14. Two places, both **On** (not Ask): in **Mini Hub > Permissions**, "Mini may use" for **Music on the phone** and **Controlling music on the phone**; and in the phone app's Permissions, **From my PC** for the same two rows. (The phone-side switch that matters is From my PC.) With Ask on "Music on the phone" the PC cannot read the phone in the background and shows "Phone: set Music on the phone to On (not Ask) for the PC to read it." After changing the hub switch, toggle Show in the bot (or wait up to 5 minutes) so the PC looks again.
15. Play something on the phone. Within about 30 seconds the **Music page's line** in Customize and the hub tile show "Phone: ..." (and "PC: ..." for the PC when both play). The line under the crab stays the PC's.
16. Control the phone from the hub tile: previous, play/pause, next. With From my PC for **Controlling music on the phone** set to Ask (allowed for control, not for the poll), the tile says "Waiting for you on the phone." until you answer.
17. "Hey Mini, play Starboy on my phone" (or with the app named). The song starts in a music app that supports it. If Android blocks the start, a notification with a **Play** button appears and Mini says "I put a Play button on your phone."; tap it and it plays.
18. An app without play-from-search: Mini says "I can't play in <App> on the phone yet."
19. Switch From my PC off for the music control: the phone refuses and the sentence says which switch is off.
20. Check the phone's audit list and the hub's Activity: there is no row every 30 seconds for the poll. Controls and songs do have rows.

**The hub tile**

21. Open Mini Hub: the **Now playing** tile lists the PC and the phone, titles as plain text. With Show off in the bot it says so; with Control off it says "PC: Let Mini control music is off."

## Whole-build review

One fresh reviewer read both repos' whole diff against the spec. Verdict: fix before use. It found four things, all fixed in one wave and re-reviewed clean:

- Claude could read the phone's song titles through the general hub tool without the data label. Now labelled.
- With the hub grant off, the PC polled the phone every 30 s and wrote an audit row each time. Now 5 minutes back-off, and an immediate poll when you change a music switch.
- A phone set to Ask would have questioned you on every poll. Polls no longer wait for it; use On, not Ask.
- This report and the README had wrong statements (installer not rebuilt, the hub switch missing, the strip being PC-only). Corrected.

Still true and unverified: nothing was run on a real phone, against real Spotify, or with the real Windows media list playing; the overlay screens were checked headless only. Minor items left on purpose are in the build ledger (no heartbeat for a silently hung helper, the hub cannot cancel an abandoned approval, a phone coming online can take up to 5 minutes to be noticed after a failure).
