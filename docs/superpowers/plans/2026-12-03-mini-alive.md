# Mini alive: a crab that reacts, dresses up, shows the PC's status, and looks the same on the phone — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Mini (Clawd, unchanged) leaves its spot when nothing is happening and reacts to what the PC itself reports,
wears add-ons from a wardrobe, learns moves from one sentence, shows the PC's vital numbers in a strip and a panel,
gets a themed menu and Customize window in the Claude look, and is drawn on the phone as the same crab wearing the
same things.

**Architecture:** Everything a bot is, wears and does is data in the plugin's `shared/` folder (settings, checkers,
the built-in catalogue). The runtime reports a ready-made **look** with its state and hands the catalogue to the PC
bot once. The PC bot (C#) draws add-on layers on Clawd, runs a move player over window rectangles, reads the PC's
sensors itself and keeps the readings to itself. The hub copies the look from the runtime's state into one new,
optional device-link frame; the phone checks it, stores it and draws the crab from it.

```
 PC bot (overlay, C#)                  runtime (Node)                      hub core (Node)               phone app (Kotlin)
 --------------------                  --------------                      ---------------               ------------------
 GET /v1/wardrobe (once) <------------ shared/wardrobe.mjs (catalogue)
 GET /v1/state (400 ms) <------------- state.look = lookFor(profile)  --> mini.ts read() (300/2000 ms)
   draws Clawd + worn add-ons            { avatar, skin, sprite?, worn }     phones.pushLook(): on connect
   move player, sensors, strip, panel                                        and when the look differs --> { t: 'look', look }
   (readings never leave this box)                                                                         Frames.parse -> LookStore
                                                                                                           SpriteView draws Clawd
```

**Tech Stack:** As today. Plugin: plain ES modules in `shared/`, Node 24 runtime, the mod's TypeScript hooks, C# 5
WinForms compiled by Windows PowerShell 5.1's `Add-Type`. Hub: Node 24 core with zod 4 in `protocol/`. Phone: Kotlin,
Android Views, org.json. No new library anywhere; no font files added.

**Spec:** `docs/superpowers/specs/2026-12-03-mini-alive-design.md` (binding). Also `docs/superpowers/specs/2026-11-22-claude-look-design.md`
(the look), `design/tokens.json` (the values), `.superpowers/build-rules.md`, `AGENTS.md`.

## Rulings needed

Each is a place where the design and the code disagree. The tasks are written to the recommendation; the owner may
overrule any of them before the task that owns it starts.

1. **Customize applies on Save today, not at once.** The design says Dress up changes "show at once on the preview
   and on the real bot, as today", but `SettingsWindow.cs` applies nothing until Save. **Recommendation:** Dress up
   (wearing) and the Moves tab's switches and deletes apply at once, one change each, with "none" as the undo; the
   Bot and Panel tabs keep Save and Cancel as today. *If wrong:* the owner expects a Save button on Dress up (one
   button added later). (Task 3, Task 4)
2. **"What exists today" lists two things the window does not have.** The Bot tab is to keep "how it talks" and the
   Panel tab "shortcuts", but today's window has neither. **Recommendation:** the Bot tab gains Tone (a choice) and
   Notes (a text box, 280 characters), both existing profile fields with existing checks; the Panel tab lists the
   five shortcuts read-only with the line "Change them with /mini-bot set." *If wrong:* two rows to remove. (Task 3)
3. **Use it, Try again, Cancel live in the panel, not in the preview window.** The design puts them on the preview;
   the code puts every answer in the panel's card (`cards.askTicket`, answered only with the overlay key) and the
   preview says "Answer in the bot's panel". **Recommendation:** keep the answers in the panel card for moves and
   add-ons, exactly as for `design_bot`; the preview window only shows. *If wrong:* the owner looks for buttons on the
   preview (the hint line tells them where). (Task 6)
4. **The window grows, and the stored position is the window's corner.** Headroom for a 6-row hat plus a lift of 3
   and a lean of 2 needs 9 cells above and 4 either side; today's padding gives 7.2 and 3.36. A custom (dragged)
   position is stored as the window's top-left, so growing the padding moves Clawd once. **Recommendation:** grow the
   padding once, for every look, so nothing moves when a hat goes on later; accept a one-time shift of at most about
   2 cells for a bot at a dragged spot after the update. *If wrong:* the owner drags the bot once. (Task 3)
5. **Old characters on the phone.** The design gives the phone drawers for Clawd and for sprite bots only.
   **Recommendation:** a bot on `blob`, `robot`, `cat`, `ghost` or `bunny` is drawn on the phone as Clawd in that
   bot's body colour. *If wrong:* the phone shows the crab where the PC shows a blob; a drawer can follow. (Task 8)
6. **`/mini-bot set skin|accent|avatar` and `design_bot`'s `avatar`, `skin`, `accent`.** The design stops offering these
   choices in the wardrobe and the Customize window. **Recommendation:** the typed command and the tool keep accepting
   them (the settings format still does); only the help's example changes from `set skin ocean` to `set size large`.
   *If wrong:* a later change removes three fields. (Task 6)
7. **The tray icon.** Left-click toggles show/hide today; the design says "the tray icon opens the same popup".
   **Recommendation:** right-click on the tray opens the popup (at the pointer); left-click keeps show/hide. *If
   wrong:* one line swaps them. (Task 2)
8. **The builder's walk-through cannot do what only the owner may.** The design asks the builder to unplug the charger,
   switch Wi-Fi off and on, lock and unlock, send a prompt and open the microphone. Switching the network drops the
   owner's hub and phone link; unlocking needs the owner; a prompt needs a Claude session; the microphone needs a grant
   (a consent surface). **Recommendation:** builders fire every trigger through the practice switch (Testing safely)
   and use a practice card for "a question appears"; the real charger, Wi-Fi, lock, prompt and microphone checks are
   in Owner steps. *If wrong:* nothing is skipped, only moved to the owner.

## What already exists (not planned again)

- **Clawd** (`runtime/overlay/Clawd.cs`): the 24 × 15 grid, body cols 3–20 rows 0–11, eyes at cols 6 and 17 rows 3–5,
  arms 3 × 3 at cols 0 and 21 (row 6 down, row 2 up), legs 2 × 3 at cols 4, 7, 15, 18 from row 12, shadow row 15;
  `PoseFor(look, phase, listening, t)` with eyes open/left/right/closed/wink, arms down/up/one-up, feet both/left/right,
  hop; the meal (`Meal.cs`) squash and shake. Body colour `Ui.Skin(look.Skin)`, default rgb(215,119,87).
- **Sprite bots** (`Sprite.cs`): `Sprite.From(profile)` cached by JSON text, `Draw(...)` with idle/blink/listening/
  thinking/working/done/error pictures and lift/shift fallbacks.
- **Painter** (`Painter.cs`): `Look` (Avatar, Skin, Accent, Name, Idle, Speed, Reduced, Size, Meal, Sprite, `ArtKey`),
  `BodyPx(size)` (72/96/144 px at 100%, whole cells), `PadX = 0.14 s`, `PadTop = 0.30 s`, `WindowSize`, `RenderWindow`,
  `RenderIcon`, `DrawCharacter`, `IsAnimated`.
- **The bot window** (`BotWindow.cs`): layered, click vs drag by a 5 px threshold, `Clicked`, `Dragged`,
  `MenuRequested`, `Redraw(t, force)` keyed on what is visible.
- **The app** (`App.cs`, 2,100 lines): `Refresh` polls `/v1/state` every 400 ms; `Tick` every 40 ms; `Apply()` builds
  `look`, palette, panel, badge, pill; `ShowMenu(Point)` builds a `ContextMenuStrip` with `ThemedMenuRenderer`;
  `BuildTray()` builds a second, shorter `ContextMenuStrip`; `BuildAssistantMenu()`, `BuildPermissionsMenu()`;
  `ShowPoint`/`WalkTo`/`TickPoint` (the one walk that exists: beside a pointed spot and back, 550 ms eased);
  `PlaceBot()` from the profile's anchor or custom x, y; `OnSessionSwitch` (lock/unlock); `ShowCard`/`EndCard`/
  `OnChoice`; `ShowPreview` for a card whose `preview.profile` is set; the access badge (`BuildBadge`/`ApplyBadge`),
  centred at the top of the primary work area, never tied to the bot.
- **The look today** (`Theme.cs`): `Palette` (Bg, Fg, Muted, Subtle, Field, UserMessage, Border, Accent, Shimmer,
  AccentText, Success, Warning, Danger, Permission, IsDark) with Claude Code's terminal values; `Ui.Font` (Segoe UI),
  `Ui.Mono` (Cascadia Mono, else Consolas), `Ui.Px`, `Ui.Skin`, `Ui.AccentColor`. `ThemedMenu.cs` recolours a
  `ContextMenuStrip`. `Controls.cs`: `Shapes.Round`, `IconButton`, `PromptBox`, `PickerButton`, `TextButton`,
  `ChoiceStrip`, `VoiceMeter`.
- **Customize** (`SettingsWindow.cs`): one form with Avatar, Skin, Accent, Size, Animation, Panel theme, Position, Long
  replies, Chat panel reset, Opacity, a bot picker (New, Delete), Save and Cancel; `RoundField` and `NamePrompt` live in
  the same file.
- **The preview** (`PreviewWindow.cs`): a `NoActivateForm` beside the bot and panel, the bot at its real size and six
  state cells, the hint "Nothing has changed yet. Answer in the bot's panel."
- **Window reading** (`Native.cs`): `EnumWindows`, `IsIconic`, `GetWindowRect`, `DwmGetWindowAttribute`
  (`DWMWA_EXTENDED_FRAME_BOUNDS`, `DWMWA_CLOAKED`), `GetWindowThreadProcessId`.
- **Settings** (`shared/config.mjs`): `CONFIG_VERSION = 4`, `defaultProfile`, `defaultConfig`, `normalizeProfile`,
  `normalizeConfig`, `checkSprite` (the model for every new checker: `{ value } | { error }` with a sentence naming
  the fault), `keepWhatACopyCannotHold(incoming, current)` (the guard; called by `PUT /v1/config`), `checkPatch`,
  `patchProfile`, `patchSettings` with `SETTINGS_KEYS`, `applyOp` (`create | select | rename | delete | update |
  settings | move | resize`), `designBot`/`adoptBot`. The file has no imports, on purpose: it runs in the mod and in
  Node. Its types are in `shared/config.d.mts`; `hooks/lib/types.ts` re-exports.
- **Runtime** (`runtime/lib/runtime.mjs`): `VERSION = 8`; `state()` (config, permissions, indicator, card, activity,
  computer, …); `POST /v1/bots/design` (a card `bot-preview` with Use it / Try again / Cancel, `preview: { profile }`,
  5 minutes, adopts only on `use`); `MAX_BODY_BY_ROUTE`; `persist()` writes `runtime-state.json`.
- **Hooks**: `TOOLS` in `hooks/lib/computer.ts` (`design_bot`, `get_bot`, …), `serveControl` (subagents get
  `MAIN_ONLY`; version gates through `GET /v1/health`), `serveDesign` waits on the card ticket; `designCommand` in
  `hooks/lib/assistant.ts` submits a prompt with `submitSoon`; `commands.ts` dispatches `/mini-bot <word>` and holds
  `HELP`; `catalog.ts` `OWN` lists `/mini-bot` entries for the bot's `/` picker; `bridge.ts` labels tools;
  `register.ts` registers `TOOLS` on the PC and only `SHARED_TOOLS` (`hooks/lib/phone.ts`) on Android.
- **Skill** `skills/design-bot/SKILL.md`: Steps, What to take from their words, Drawing the sprite, The states, A
  complete example (the first ```` ```json ```` block, which `runtime/test/features.test.mjs` parses), Things the bot
  cannot be.
- **Hub:** `core/src/connectors/mini.ts` `miniConnector` polls `GET /v1/state` (300 ms busy, 2000 ms idle) and `read(raw)`
  keeps a `MiniState`; `core/src/hub.ts` wires `deps.mini.onChange`; `core/src/link/phones.ts` `Phones` sends
  `welcome` on connect and `settings` on grant changes (`#sentCollect` per device, `DeviceLink.send(id, frame)`);
  `protocol/src/link.ts` `linkFrame` is a zod discriminated union on `t` (19 kinds); `protocol/test/link.test.ts`
  parses every file in `protocol/examples/link/valid` and `invalid` and lists the kinds; an unknown `t` from a phone
  after hello is logged and dropped.
- **Phone:** `overlay/SpriteView.kt` (`enum class State { Idle, Listening, Thinking, Working, NeedsYou, Asleep }`, a
  disc, a 12 × 10 bot, a red ring for listening and a blinking accent ring for needs you, a label band, a 400/160 ms
  ticker, no reduced-motion handling); `overlay/Overlay.kt` (bubble 64 × 80 dp; `refreshSprite()` priority);
  `overlay/ApprovalCard.kt` (a 40 dp `SpriteView` in NeedsYou); `link/Frames.kt` (`Frames.parse` returns null for an
  unknown `t`); `link/HubLink.kt` (`else -> {}` ignores it); `Phone.kt` builds `HubLink(...)` and the `SharedPrefs`
  stores (`"look"` is already taken by `ui/look/Look.kt` for the theme); `Look.stillness(context)` reads the system's
  "remove animations"; `link/LinkTest.kt` `FramesTest` reads `../../protocol/examples/link`. App `versionCode = 5`,
  `versionName = "0.5.0"`.

## Global Constraints

- **The owner commits.** No task runs `git commit`, `push`, `stash`, `reset`, `checkout -- …`, `add` or anything
  else that changes git's index, refs or history, in `F:\claude mini-bot` or `F:\mini-hub`.
- **No new test files, suites, seed or demo data.** Test cases are added only inside existing files, and only for a
  checker or pure function: `tests/features.test.ts`, `tests/profiles.test.ts`, `runtime/test/features.test.mjs`
  (settings checkers, the guard, the look), `protocol/test/link.test.ts` (frame parsing), `android/.../link/LinkTest.kt`
  (frame parsing). The only new data files are the protocol's examples the design asks for:
  `protocol/examples/link/valid/look.json` and `protocol/examples/link/invalid/look-too-many-colours.json`, holding a
  made-up cap. UI and overlay work is checked by compiling, the existing suites staying green, and the walk-through
  written in each task. When a change alters what an existing test pins, update that test minimally.
- **Never disturb the owner's real bot, hub or phone.** Follow "Testing safely" below for every manual run.
- **Nothing personal** in code, comments, docs, examples or this plan's follow-ups: no names, mail addresses, serials,
  network names, account names; paths under the user's folder are written `$HOME/...`.
- **Local only.** No new network call leaves the PC or the phone. `nvidia-smi` is a local program run without a shell
  and without a window.
- **No hidden AI, nothing told to Claude.** Reactions are chosen from readings on the PC alone. Sensor readings stay in
  the overlay process: they are never posted to the runtime, never in `/v1/state`, never in the look, never in a tool
  result, never logged.
- **A move cannot do anything.** The only steps are `play`, `walk`, `sit`, `hang`, `peek`, `nap`, `wave`,
  `look-at-cursor`, `say`, `wait`, `home`. The checkers refuse unknown keys and unknown steps; the move player only
  moves the bot's own window, sets its pose and shows a text bubble.
- **The indicator never moves.** The access badge, the control frame and the listening pill keep their code and their
  places; no move, add-on or theme change touches `BuildBadge`, `ApplyBadge`, `ControlFrame` or the pill.
- **C# 5 only.** The overlay is compiled by Windows PowerShell 5.1's `Add-Type`, which uses the .NET Framework's own
  compiler (C# 5): no `$"..."` interpolation, no `?.`, no `=>` members or properties, no `nameof`, no `out var`, no
  tuples, no auto-property initializers, no `Environment.TickCount64` (use `GetTickCount64` by P/Invoke). Lambdas and
  LINQ are fine. Only the assemblies `overlay.ps1` already references.
- **`shared/config.mjs` keeps no imports.** The built-in catalogue's art lives in `shared/wardrobe.mjs` (also no
  imports); `config.mjs` holds only the built-in ids, and a test case proves the two agree.
- **Plugin facts:** the mod loader passes `$` across imports only into function declarations; type checks run with the
  hub's TypeScript; in Git Bash write files with the editor tools; set `MSYS_NO_PATHCONV=1` for `/v1/...` arguments.
- **Limits** (from the design unless marked *chosen*):

  | What | Limit |
  |---|---|
  | Add-on palette | 1–8 colours, keys one letter or digit, `#rrggbb` |
  | Add-on art | 1–21 rows, each 1–28 characters, all rows the same length; a palette key or `.` (a space reads as `.`); at least 1 filled cell |
  | Add-on `name` / `id` | name 1–40 characters; id `^[a-z0-9-]{1,40}$`; a person's own id starts `my-` (*chosen*) |
  | Custom add-ons per bot | 24 |
  | Clip (Clawd) | 1–40 steps; `eyes` open, left, right, closed, wink; `arms` down, up, one-up; `feet` both, left, right; `lift` 0–3; `lean` −2..2; `ms` 60–2000 |
  | Clip (sprite bot) | 1–12 pictures in that bot's grid and palette, `ms` 60–2000 each |
  | Habit | 1 trigger, 1–12 steps; for `thinking`, `working`, `done` exactly one step, `play` |
  | `play` | `clip` is `own` or a built-in clip id; `times` 1–10, default 1 (*chosen*) |
  | Poses (`sit`, `hang`, `peek`, `nap`, `wave`, `look-at-cursor`) | `ms` 500–15000, default 3000 (*chosen*) |
  | `wait` | `ms` 100–15000 (*chosen*) |
  | `say` | 1–60 characters after trimming, one line, no control characters; shown 4 s (*chosen*) |
  | Moves per bot | 32; a move `name` 1–40 characters, id `^[a-z0-9-]{1,40}$` |
  | `play.off` (built-ins switched off) | at most 64 ids, each a built-in habit id (*chosen*) |

- **Placement of an add-on** (one rule in three places: `checkAddon`, the protocol schema, the phone's check). The
  canvas is Clawd's grid with 6 rows of headroom above and 2 cells either side: columns −2..25, rows −6..14. With the
  art `w` wide and `h` high and `at = [x, y]`:
  - head, eyes, neck (from the body's top-left, 0, 0): `x ≥ −2`, `x + w ≤ 26`, `y ≥ −6`, `y + h ≤ 15`;
  - hand (from the right arm's top-left, (21, 2) up and (21, 6) down): `21 + x ≥ −2`, `21 + x + w ≤ 26`, `2 + y ≥ −6`,
    `6 + y + h ≤ 15`;
  - feet (from each leg's top-left, (4|7|15|18, 12)): `4 + x ≥ −2`, `18 + x + w ≤ 26`, `12 + y ≥ −6`, `12 + y + h ≤ 15`.
- **The shared description of Clawd** (the "one description" the design asks for): the numbers in the first bullet of
  "What already exists", the pose parts above, and the placement rule. `Clawd.cs` and the phone's `ClawdArt.kt` each
  carry this table in their header comment, and neither changes a cell of the crab.
- **Thresholds** (design): `battery-low` at ≤ 20% and again at ≤ 10%; `cpu-busy` ≥ 90% for 30 s; `memory-high` ≥ 90%;
  `hot` System ≥ 85 °C or Graphics ≥ 85 °C; `disk-low` system drive ≤ 10% free; `late-night` once after 01:00 (until
  05:00, *chosen*); each fires on becoming true and not again until it has been false; at most one reaction a minute;
  a held reaction plays if still true and ≤ 10 minutes old. Strip colours: warn at ≥ 80% / ≥ 80 °C, danger at ≥ 90% /
  ≥ 85 °C. Idle habits stop on battery below 20%.
- **Timings:** readings every 2 s while the strip or panel shows, every 15 s otherwise while React to my PC is on,
  none when both are off; `nvidia-smi` at most once every 5 s, only while the panel is open or a `hot` reaction is on,
  3 s time-out then killed; window rectangles read at most 4 times a second and only while a move needs them; How
  often (*chosen*): rarely = an idle habit every 6–10 min, sometimes = every 2–4 min, often = every 40–90 s, at random
  in the span; nothing for the first 60 s after the bot starts.
- **Words:** plain, short, sentence case, no exclamation marks in a row, no "successfully". Exact strings are given
  where they matter.
- **The look:** values copied from `F:\mini-hub\design\tokens.json` into `Theme.cs` with a comment naming the file;
  dark is the default; outline 2 px, card shadow 4 px, button shadow 3 px, square corners; Archivo and JetBrains Mono
  when installed, else Segoe UI and Cascadia Mono/Consolas.
- **Versions:** plugin **0.9.1** (0.10.0 belongs to Phase 5's plan; a patch number between leaves every later plugin
  number as it is); runtime `VERSION` **9**; phone app **0.5.1, `versionCode = 6`**; hub stays **0.1.0**. Task 9 moves
  the later plans' numbers that collide (listed there).
- **Checks** (run what the task touched; all of them in Task 9). Plugin, from Git Bash:
  ```
  cd "/f/claude mini-bot"
  claude plugin validate .
  claude plugin test .
  MINI_BOT_HOME="$(mktemp -d)" node --test runtime/test/*.test.mjs
  node F:/mini-hub/node_modules/typescript/bin/tsc -p .
  powershell.exe -NoProfile -ExecutionPolicy Bypass -File runtime/overlay.ps1 -CompileTo "$(cygpath -w "$(mktemp -d)")\\overlay-check.dll"
  ```
  The last line (added in Task 1) compiles every `runtime/overlay/*.cs` to a scratch file and prints `compiled`, or the
  compiler's errors and exit code 1. It never loads or runs the bot and never touches the bot's DLL cache. Hub:
  `cd /f/mini-hub && npm run check && npm test`. Phone: `cd /f/mini-hub/android && ./gradlew :app:testDebugUnitTest
  :app:assembleRelease`. Never `npx tsc`.

### Testing safely (every manual run in this plan)

- **A practice bot, never the owner's.** In Git Bash: `S="$(mktemp -d)"; export MINI_BOT_HOME="$S/bot"
  LOCALAPPDATA="$S/local" MINI_BOT_PRACTICE=1; mkdir -p "$MINI_BOT_HOME" "$LOCALAPPDATA"`. `LOCALAPPDATA` keeps the
  compiled DLL out of the owner's cache; `MINI_BOT_PRACTICE=1` shows the practice submenu (Task 5) and nothing else.
- **Practice settings, written once into `$MINI_BOT_HOME/runtime-state.json` with the Write tool** (scratch, never
  tracked): `{"config":{"version":5,"onboarded":true,"startup":{"mode":"manual","stopWithSession":false},
  "hotkey":{"toggle":"off","talk":"off","look":"off","summarize":"off","terminal":"off"},"live":{"speak":"off"},
  "assistant":{"session":false,"offered":true},"profiles":[{"id":"default","name":"Practice","position":{"anchor":"top-left"}}]}}`.
  Every shortcut is off, so nothing clashes with the owner's bot.
- **Start and stop:** `cd "/f/claude mini-bot" && node runtime/server.mjs --serve` (background). The token and port are
  in `$MINI_BOT_HOME/runtime.json`; call routes with `curl -s -H "authorization: Bearer $TOKEN"` and
  `MSYS_NO_PATHCONV=1`. Stop with `POST /v1/shutdown`, then delete `$S`.
- **Never** in the practice bot: Start with my PC (it writes the Windows start-up entry), Keep a Claude session
  running, Listen for its name, Full access, any Permissions item, a card's buttons (Use it, Try again, Cancel, Allow,
  Yes); never a real Claude Code session against the practice runtime (see the test-isolation note in `docs/10` >
  Testing safely). Never touch the owner's running bot, hub, tray icon or phone. Screenshots, if any, show only the
  practice windows; delete `F:\claude mini-bot\.playwright-mcp` if a browser tool made it.
- **Hub practice:** `MINI_HUB_HOME="$(mktemp -d)"` for any run of the core; no phone is linked to it.
- **Phone:** nothing is installed by a builder. The controller installs the release APK only if a phone is connected,
  with `adb install -r` (never `-g`). No `adb input`, no consent surface.

## Review Focus

1. **RF1 A move does something.** A habit, clip, add-on or say text with an unknown key, an unknown step, a value out
   of range, markup or a control character is refused with a sentence naming the field; the player has no code path to
   input, files, processes, the screen's pixels or the runtime's prompt route (Task 1 tests; Task 4 review).
2. **RF2 Mini hides what Claude is doing.** The moment a card, listening, computer control, an error or a pointed spot
   starts, whatever plays stops and Mini is home with the standard pose; the panel's words still say what Claude does;
   the badge and the control frame never move (Task 4 walk-through and review).
3. **RF3 An older session wipes the new fields.** A version-4 copy pushed by a session that runs 0.9.0 code keeps
   every bot's `addons`, `wearing`, `moves`, `play` and the global `status`; a version-4 file reads as version 5 with
   the defaults (Task 1 tests).
4. **RF4 Made-up numbers.** A reading the PC does not give is absent from the strip and "not available" in the panel;
   nothing is estimated, "System" is never called "CPU", a thermal zone outside 1–120 °C counts as absent (Task 5).
5. **RF5 Mini is in the way.** A full-screen window in front, a locked session, the caret, the pointer, the prompt
   panel, the bot's own windows and a maximized window are never stood on or covered; nothing is read while both
   switches are off (Tasks 4, 5).
6. **RF6 The phone keeps a good look.** An invalid look (too many colours, a row of the wrong length, two items in one
   slot, a sprite out of range) is ignored and the last good one kept; an old app ignores the frame; an old hub never
   sends it (Tasks 7, 8 tests).
7. **RF7 Keyboard and screen readers.** The popup, its submenus and the Customize tabs work without a mouse, with focus
   visible and accessible names on every row and tile (Tasks 2, 3 walk-throughs).

**Order and what may run side by side.** Two lanes. Lane A, in order: Task 1 → 2 → 3 → 4 → 5 → 6 (each of 2–6 edits
`App.cs` and builds on the one before). Lane B: Task 7 → 8 (8 reads 7's example files); it touches only `F:\mini-hub`
and needs nothing from lane A but the shapes pinned in Task 1, so it may run beside lane A once Task 1 is done. Task 9
comes last. The split follows the brief's suggestion, with one change: `PreviewWindow` gets the look in Task 2 and
moves and add-ons in Task 6, because only Task 6 has a move or add-on to show.

---

### Task 1: Settings, the built-in catalogue, the checkers, and the look in the runtime's state

**Repository:** `F:\claude mini-bot`. **Files:**
- Modify: `shared/config.mjs`, `shared/config.d.mts`, `runtime/lib/runtime.mjs`, `runtime/overlay.ps1`,
  `hooks/lib/types.ts` (re-exports)
- Create: `shared/wardrobe.mjs`, `shared/wardrobe.d.mts`
- Test (cases added): `tests/profiles.test.ts`, `tests/features.test.ts`, `runtime/test/features.test.mjs`

**Interfaces:**
- Consumes: nothing new.
- Produces (`shared/config.mjs`):
  ```js
  export const CONFIG_VERSION = 5
  export const ADDON_SLOTS = ['head', 'eyes', 'neck', 'feet', 'hand']
  export const BUILTIN_ADDON_IDS = { head: ['cap', 'beanie', 'wizard-hat', 'crown', 'headphones'], eyes: ['glasses', 'sunglasses'],
                                     neck: ['scarf', 'bow-tie'], feet: ['boots', 'sneakers'], hand: ['mug', 'flag'] }
  export const BUILTIN_CLIP_IDS = ['droop', 'fan', 'shake', 'cheer', 'shiver', 'yawn', 'look-around', 'hop', 'stretch']
  export const IDLE_HABIT_IDS = ['walk-taskbar', 'sit-window', 'hang-title', 'peek-edge', 'nap', 'watch-cursor']
  export const PC_TRIGGERS = ['battery-low', 'charger-in', 'charger-out', 'cpu-busy', 'memory-high', 'hot', 'disk-low',
                              'network-lost', 'network-back', 'welcome-back', 'late-night', 'window-gone']
  export const CLAUDE_TRIGGERS = ['thinking', 'working', 'done']
  export const TRIGGERS = ['idle', ...CLAUDE_TRIGGERS, ...PC_TRIGGERS]
  export const REACTION_IDS = PC_TRIGGERS.map(t => `react-${t}`)        // one built-in reaction per PC trigger
  export const STEPS = ['play', 'walk', 'sit', 'hang', 'peek', 'nap', 'wave', 'look-at-cursor', 'say', 'wait', 'home']
  export const PLACES = ['taskbar', 'window-top', 'screen-edge', 'cursor', 'home']
  export const OFTEN = ['rarely', 'sometimes', 'often']
  export const SKIN_HEX = { claude: '#d77757', sunrise: '#f4a259', ocean: '#5aa9e6', forest: '#62b77f', berry: '#b76bc9', slate: '#8e9aaf' }
  export const MAX_ADDON_COLORS = 8, ADDON_MAX_WIDTH = 28, ADDON_MAX_HEIGHT = 21, MAX_CUSTOM_ADDONS = 24, MAX_MOVES = 32,
               MAX_CLIP_STEPS = 40, MAX_CLIP_PICTURES = 12, MAX_HABIT_STEPS = 12, MAX_SAY = 60
  export const checkAddon = (raw) => ({ addon } | { error })
  export const checkClip = (raw, sprite /* the bot's Sprite or undefined for Clawd */) => ({ clip } | { error })
  export const checkHabit = (raw, { hasOwnClip }) => ({ habit } | { error })
  export const checkMove = (raw, profile) => ({ move } | { error })
  export const designMove = (config, spec) => ({ move, profileId, isNew } | { error })
  export const adoptMove = (config, profileId, move) => Result          // { config, message } | { error }
  export const designAddon = (config, spec) => ({ addon, profileId, isNew } | { error })
  export const adoptAddon = (config, profileId, addon) => Result        // saved into addons and worn in its slot
  export const lookFor = (profile, builtinAddons) => Look               // see the shape below
  ```
  `applyOp` gains `{ op: 'wear', slot, id }` (`id` null takes the slot off), `{ op: 'switch-move', id, on }` (a
  built-in id adds to or removes from `play.off`; an own move sets its `on`), `{ op: 'delete-move', id }`, `{ op:
  'delete-addon', id }` (also takes it off). `checkPatch` accepts `play` (`on`, `often`) and `wearing`; `patchSettings`
  accepts `status` (`strip`, `react`).
- Produces (`shared/wardrobe.mjs`, data only, no imports): `export const ADDONS` (13 add-ons, ids exactly
  `BUILTIN_ADDON_IDS`), `export const CLIPS` (Clawd clips, ids exactly `BUILTIN_CLIP_IDS`), `export const HABITS`
  (built-in moves: the six idle habits and the twelve reactions, ids exactly `IDLE_HABIT_IDS` and `REACTION_IDS`).
- Produces (runtime): `VERSION = 9`; `state().look`; `GET /v1/wardrobe` → `{ addons: ADDONS, clips: CLIPS, habits: HABITS }`.
- Produces (`runtime/overlay.ps1`): a `-CompileTo <path>` parameter.

**The shapes (exact JSON):**

```json
// an add-on
{ "id": "cap", "name": "Cap", "slot": "head", "palette": { "a": "#2f6fdf", "b": "#1b3f80" },
  "art": ["..aaaaaa..", ".aaaaaaaa.", "bbbbbbbbbb"], "at": [7, -3] }

// a clip for Clawd (each key but ms may be left out: open, down, both, 0, 0)
{ "steps": [ { "eyes": "left", "arms": "down", "feet": "left", "lift": 0, "lean": -1, "ms": 150 },
             { "eyes": "left", "arms": "down", "feet": "right", "lift": 0, "lean": -2, "ms": 150 } ] }

// a clip for a bot with its own sprite (rows: the sprite's height, each its width, its palette's keys)
{ "pictures": [ { "rows": ["....", "..."], "ms": 200 } ] }

// a habit
{ "trigger": "idle", "steps": [ { "do": "walk", "to": "taskbar" }, { "do": "play", "clip": "own", "times": 2 },
                                { "do": "say", "text": "Smooth." }, { "do": "wait", "ms": 1500 }, { "do": "home" } ] }
// other steps: { "do": "sit" | "hang" | "peek" | "nap" | "wave" | "look-at-cursor", "ms": 3000 }

// a move (what a person keeps; built-in habits in wardrobe.mjs have the same shape without "on")
{ "id": "moonwalk", "name": "Moonwalk", "on": true, "clip": { "steps": [ … ] }, "habit": { … } }

// the profile gains
"addons": [ /* the person's own add-ons, ids "my-…" */ ], "wearing": { "head": "cap", "eyes": "glasses" },
"moves": [ /* moves */ ], "play": { "on": true, "often": "sometimes", "off": [] }

// the config gains, beside the profiles
"status": { "strip": false, "react": true }

// the look (state.look, and the link frame's "look")
{ "avatar": "clawd", "skin": "#d77757", "worn": [ /* full add-on objects, at most one per slot, slot order */ ] }
{ "avatar": "custom", "skin": "#d77757", "sprite": { "width": 16, "height": 16, "palette": { … }, "frames": { … } }, "worn": [] }
```

`skin` in the look is always a hex: a named skin through `SKIN_HEX`, a stored hex as it is. `worn` is empty unless the
avatar is `clawd`; an id in `wearing` that is neither built in nor in `addons` is dropped by `normalizeProfile`.

- [ ] **Step 1: Add the compile-only path to `runtime/overlay.ps1`.** `param([string]$CompileTo)` at the top. When
  given: delete the file if it exists, `Add-Type -Path <the same sorted sources> -ReferencedAssemblies <the same list>
  -OutputAssembly $CompileTo`, write `compiled`, `exit 0`; on a compile error write the error to stderr and `exit 1`.
  It returns before the cache folder is computed. Without the parameter nothing changes.
- [ ] **Step 2: Run the compile check on today's sources.** Run the last command of Global Constraints > Checks.
  Expected: `compiled`, exit 0. This is the baseline every later task repeats.
- [ ] **Step 3: Write the failing checker cases.** In `tests/features.test.ts` (pure functions, no `$`):
  - `test('an add-on is checked cell by cell, and says exactly what is wrong')` — a valid cap passes and comes back with
    spaces read as `.`; nine colours → `'An add-on has 8 colours at most.'`; a 29-wide row → `'art row 1 is 29 characters; an add-on is 28 wide at most.'`;
    unequal rows → `'art row 2 is 9 characters; every row is 10 (the first row\'s length).'`; an unknown key → `'art row 3 uses "z", which is not in the palette. Use a palette key, or "." for nothing.'`;
    a cap at `[7, -7]` → `'The cap reaches above the 6 rows of headroom: move "at" down or make the art shorter.'`;
    a slot `'tail'` → `'slot is one of: head, eyes, neck, feet, hand.'`.
  - `test('a move is checked like a sprite, and every kind of wrong value is named')` — an unknown step `jump` →
    `'"jump" is not a step. The steps are: play, walk, sit, hang, peek, nap, wave, look-at-cursor, say, wait, home.'`;
    `lift: 4` → `'clip.steps[1].lift is a whole number from 0 to 3.'`; `ms: 50` → `'clip.steps[1].ms is a whole number from 60 to 2000.'`;
    41 steps → `'A clip has 40 steps at most.'`; a trigger `bored` → `'habit.trigger is one of: idle, thinking, …'` (the
    full list); a `working` habit with `say` → `'A habit for working has exactly one step: play.'`; `say` of 61
    characters or with a newline → `'say is plain text of 1 to 60 characters on one line.'`; `walk` to `desk` →
    `'walk.to is one of: taskbar, window-top, screen-edge, cursor, home.'`; `play` of `own` with no clip →
    `'This move has no clip of its own: add "clip", or play a built-in one (droop, fan, …).'`; an extra key
    `run: "calc"` on a step → `'steps[1] has "run", which is not part of a step.'`.
  - `test('the built-in catalogue matches the ids the settings know, and every piece of it passes its checker')` —
    imports `shared/wardrobe.mjs`; ids equal `BUILTIN_ADDON_IDS`, `BUILTIN_CLIP_IDS`, `IDLE_HABIT_IDS`, `REACTION_IDS`;
    every add-on passes `checkAddon`, every clip `checkClip`, every habit `checkHabit`; every built-in `say` text is at
    most 60 characters with `{n}` counted as 3.
  - `test('the move vocabulary is at its limits: 12 habit steps, 32 moves, 24 own add-ons')` — the 13th step, the
    33rd move (`adoptMove`) and the 25th own add-on (`adoptAddon`) are refused with `'A habit has 12 steps at most.'`,
    `'A bot keeps 32 moves at most. The person can delete one in Customize > Moves.'`, `'A bot keeps 24 add-ons of its own at most. The person can delete one in Customize > Dress up.'`.
- [ ] **Step 4: Write the failing settings and guard cases.**
  - `tests/profiles.test.ts`: `test('settings from version 4 read as version 5, with play on, sometimes, and the PC status off but reactions on')`
    — `normalizeConfig({ version: 4, profiles: [{ id: 'a', name: 'A' }] })` gives `version 5`, profile `addons []`,
    `wearing {}`, `moves []`, `play { on: true, often: 'sometimes', off: [] }`, config `status { strip: false, react: true }`;
    a `wearing.head` of an unknown id is dropped; `wearing.head: 'cap'` stays.
  - `tests/features.test.ts`: `test("a copy from a session that runs older code keeps every bot's add-ons, clothes, moves and play, and the PC status")`
    — `keepWhatACopyCannotHold({ ...v4copy }, current)` keeps the four profile fields and `status` from `current`; a
    version-5 copy that turns `status.strip` on is taken as it is.
  - `runtime/test/features.test.mjs`: `test('the state carries a ready-made look: the art of what Clawd wears, or the bot\'s own sprite and nothing worn')`
    — after `wear head cap`, `state().look` is `{ avatar: 'clawd', skin: '#d77757', worn: [the cap object from wardrobe] }`;
    for a `custom` bot it has `sprite` and `worn: []`; `GET /v1/wardrobe` returns 13 add-ons, the clips and 18 habits;
    `GET /v1/health` says version 9. And `test('a copy of the settings from an older session does not take away moves, clothes or the PC status')`
    through `PUT /v1/config`.
- [ ] **Step 5: Run them to see them fail.** `claude plugin test .` and `MINI_BOT_HOME="$(mktemp -d)" node --test
  runtime/test/*.test.mjs`. Expected: the new cases FAIL (undefined exports, version 4, no look); the old ones PASS.
- [ ] **Step 6: Implement the checkers and settings in `shared/config.mjs`.** Constants and signatures as in
  Interfaces. Order of checks inside each checker: the shape, then each field in the order of the JSON above, first
  fault wins, a sentence that names the field and the allowed values (the strings in Steps 3–4 are exact; steps, rows
  and pictures are counted from 1, as `checkSprite` counts rows). Placement
  uses the table in Global Constraints. `checkMove(raw, profile)`: `name` 1–40, `on` boolean (default true), `clip`
  through `checkClip(raw.clip, profile.avatar === 'custom' ? profile.sprite : undefined)`, `habit` through `checkHabit`
  with `hasOwnClip`; a `play` naming a clip that is neither `own` nor built in is refused. `normalizeProfile` reads the
  four new fields (dropping what fails a checker, quietly, as it does for a bad sprite; at most 24 add-ons and 32 moves
  kept); `normalizeConfig` reads `status`; `CONFIG_VERSION = 5` and its comment line "5: add-ons, moves and play in each
  bot, the PC status beside them". `keepWhatACopyCannotHold`: when `isOld`, each profile also takes `addons`, `wearing`,
  `moves`, `play` from `mine`, and the copy takes `status` from `current` (also when a newer copy lacks `status`
  altogether). `designMove(config, spec)`: `spec` is `{ bot?, name, about?, replace?, clip?, habit }` — `bot` a bot's
  name (default the active one), `replace` the name of one of its own moves; returns the move with a fresh id (slug of
  the name, `-2`, `-3` … against that bot's moves and the built-in ids). `designAddon(config, spec)`: `{ bot?, name,
  slot, palette, art, at, replace? }`; refused for a bot that is not Clawd with `'Add-ons are for the crab. This bot has its own look: describe the hat in its design instead (design_bot).'`;
  the id is `my-` + slug. `lookFor(profile, builtinAddons)` as in the shapes. Keep `config.mjs` free of imports.
- [ ] **Step 7: Write `shared/wardrobe.mjs` and `shared/wardrobe.d.mts`.** The 13 add-ons (art within the placement
  rule; pixels are the builder's, readable at the small size), the clips, the six idle habits (walk the taskbar; sit on
  a window's top with legs over the edge; hang from a title bar; peek from behind a window's edge; nap; follow the
  cursor with its eyes) and one reaction per PC trigger (for example `react-battery-low`: `play droop`, `say "Battery
  at {n}%"`; `react-hot`: `play fan` 3 times; `react-window-gone`: `walk taskbar`, `play shake`). Built-in habits make
  sense on a bot that is not Clawd (they use walks, `say`, `wait`, `home`, and clips that read as lift and lean). A
  `say` may hold `{n}`, replaced by the reading that fired it; only built-ins are given a reading. The `.d.mts` declares
  `ADDONS: Addon[]`, `CLIPS: ({ id: string } & Clip)[]`, `HABITS: BuiltinMove[]`, with the types added to
  `config.d.mts` (`AddonSlot`, `Addon`, `ClipStep`, `Clip`, `Step`, `Habit`, `Move`, `Play`, `Status`, `Look`).
- [ ] **Step 8: Report the look and hand over the catalogue in `runtime/lib/runtime.mjs`.** Import `ADDONS, CLIPS,
  HABITS` from `../../shared/wardrobe.mjs`. `state()` gains `look: lookOf()`, computed once per `config` object (the
  pattern of `settingsKey()`). Route `'GET /v1/wardrobe': () => ({ addons: ADDONS, clips: CLIPS, habits: HABITS })`.
  `VERSION = 9` with the comment "9: add-ons, moves, the look in the state, the wardrobe". `MAX_BODY_BY_ROUTE` for
  `PUT /v1/config` stays 1 MiB (24 add-ons × 12 bots fit).
- [ ] **Step 9: Re-export the new names in `hooks/lib/types.ts`.**
- [ ] **Step 10: Run the checks for what this task touched.** `claude plugin validate .`, `claude plugin test .`,
  `MINI_BOT_HOME="$(mktemp -d)" node --test runtime/test/*.test.mjs`, `node F:/mini-hub/node_modules/typescript/bin/tsc -p .`,
  and the compile check. Expected: all PASS, `compiled`.

### Task 2: The Claude look on the PC bot, and the themed popup menu for the bot and the tray

**Repository:** `F:\claude mini-bot`. **Files:**
- Modify: `runtime/overlay/Theme.cs`, `runtime/overlay/Controls.cs`, `runtime/overlay/App.cs` (`ShowMenu`,
  `BuildTray`, `BuildAssistantMenu` → `AssistantItems`, `BuildPermissionsMenu` → `PermissionItems`, wiring),
  `runtime/overlay/PanelWindow.cs` (one event), `runtime/overlay/PreviewWindow.cs` (the look only)
- Create: `runtime/overlay/ThemedPopup.cs`

**Interfaces:**
- Consumes: Task 1's settings: profile `play.on`, config `status.strip` (changed through `api.Apply(Op("update", "patch", { play }))`
  and `Op("settings", "patch", { status })`).
- Produces:
  ```csharp
  // Theme.cs
  public class Palette { /* existing fields, plus: */ public Color Card, CardBar, Soft, Ink2, Ink3, Shadow, OnAccent, Dots, Ok; }
  public static class Ui {
      public const int Outline = 2, ShadowCard = 4, ShadowButton = 3;       // px at 100%, through Ui.Px
      public static Font Sans(float points, FontStyle style = FontStyle.Regular);  // Archivo, else Segoe UI
      public static Font Mono(float points, FontStyle style = FontStyle.Regular);  // JetBrains Mono, else Cascadia Mono, else Consolas
      public static Palette PaletteFor(string theme, string accent);              // token values
  }
  // Controls.cs
  static class Shapes { public static void Card(Graphics g, Rectangle r, Palette p, string title); public static void HardShadow(Graphics g, Rectangle r, Palette p, int offset); }
  // ThemedPopup.cs
  public enum MenuKind { Header, Action, Toggle, Submenu, Separator, QuickRow, Footer }
  public class MenuSpec { public MenuKind Kind; public string Text, Hint, Chip; public bool On, Enabled = true, Danger;
                          public Action Run; public List<MenuSpec> Children; public string AccessibleName; }
  public class ThemedPopup : Form { public static ThemedPopup Open(Point at, List<MenuSpec> items, Palette p, Look header); public event Action Closed; }
  ```

**The look values** (copied, with `// From F:\mini-hub\design\tokens.json; keep in step by hand.`): dark — ground
`#000000`, dots `#1C1C1C`, card `#0A0A0A`, card-bar `#161616`, soft `#242220`, ink `#F2EEE6`, ink-2 `#B8B2A7`, ink-3
`#8A847A`, shadow `#3A3631`, accent `#D97757`, on-accent `#000000`, ok `#3FB950`, danger `#F85149`, warn `#E3B341`;
light — ground `#F6F3EC`, dots `#D9D4CA`, card `#FFFFFF`, card-bar `#E9E5DC`, soft `#E9E5DC`, ink `#111111`, ink-2
`#4A4640`, ink-3 `#625C53`, shadow `#111111`, accent `#D9693F` (accent-ink `#A8461F` for text on light), on-accent
`#000000`, ok `#1F7A35`, danger `#C42B24`, warn `#9A6700`. The existing fields map so the panel takes the new colours
without a layout change: `Bg` = ground, `Fg` = ink, `Muted` = ink-2, `Subtle` = ink-3, `Field` = soft, `UserMessage` =
card-bar, `Border` = ink, `Success` = ok, `Warning` = warn, `Danger` = danger, `AccentText` = on-accent, `Accent` = the
token accent for `claude` (a bot's stored other accent still applies, as today), `Shimmer` = `Lighten(Accent, 0.3)`,
`Permission` keeps today's values (the tokens have none).

**The menu** (every item of today's bot menu and tray menu is in it and does what it does now):

```
[crab icon]  <bot name>                      header: the active look via Painter.RenderIcon, and the state word:
             resting | thinking | working | done | a problem | listening
Stop computer control                         only while control is on; danger colour; first focusable row
[Prompt] [Summarize Ctrl+Alt+P] [Shot] [Claude Code Ctrl+Alt+T]     QuickRow; Prompt reads "Close prompt" when open; hints from KeyHint()
-------------------------------
Dress up…                                     opens Customize on Dress up (until Task 3: today's Customize)
Teach a move…                                 added in Task 6
Play around                       [on ]       Toggle: profile play.on
Show PC status                    [off]       Toggle: status.strip (the strip itself arrives in Task 5)
-------------------------------
Change bot                <name>  ▸           the bots (the active one marked), separator, New bot…
Assistant                 <chip>  ▸           today's items; chip "session on" / "session off"
Permissions               <chip>  ▸           today's items; chip "in use" (danger) / "allowed" / "off"
Settings…                                     opens Customize on Bot (until Task 3: today's Customize)
-------------------------------
Hide (Show, when hidden)          Turn <name> off      Footer: two buttons
```

- [ ] **Step 1: Write the new values into `Theme.cs`** (the table above, both columns), `Ui.Sans` and `Ui.Mono` with the
  installed-font check done once (as `monoFace` does), and the size constants.
- [ ] **Step 2: Add `Shapes.Card` and `Shapes.HardShadow` to `Controls.cs`.** Square corners; the shadow is the
  `Shadow` colour offset right and down by `Ui.Px(offset)`, then the card fill, then a `Ui.Px(Ui.Outline)` ink outline;
  a card with a title gets a `CardBar` title strip with the title in `Ui.Mono` bold capitals. `Shapes.Round` stays for
  the panel.
- [ ] **Step 3: Write `ThemedPopup.cs`.** A `Form` (no border, `TopMost`, `ShowInTaskbar = false`,
  `WS_EX_TOOLWINDOW`), drawn as a card with the hard shadow; each focusable row is a child `MenuRow : Control` so screen
  readers see it: `AccessibleRole.MenuItem` (Toggle: `CheckButton`, `AccessibleDescription` "on"/"off"; Submenu:
  `AccessibleDescription` "has a submenu"), `AccessibleName` = the row's text plus its chip; the form's
  `AccessibleRole.MenuPopup`, `AccessibleName` "<bot name> menu". Keys: Up/Down move (skipping separators and disabled
  rows, wrapping), Home/End, Enter and Space run, Right opens a submenu (a child `ThemedPopup` beside the row, focus on
  its first row), Left or Esc closes the submenu or the popup, the Apps key and Shift+F10 close it. Focus shows a
  `Ui.Px(2)` accent outline. Mouse: hover moves focus, click runs, hover on a submenu row for 300 ms opens it. It closes
  on `Deactivate` (unless a child popup took the focus) and after a row runs. It remembers the window that was in front
  and gives the front back when closed without running anything (as `EndCard` does). It is placed so it is whole on the
  screen of `at`, opening up and left when there is no room down and right.
- [ ] **Step 4: Build the menu from data in `App.cs`.** `List<MenuSpec> MenuItems(bool fromTray)` builds the list
  above; `MenuSpec AssistantItems()` and `MenuSpec PermissionItems()` return today's items, unchanged in what they do;
  `ShowMenu(Point at)` opens `ThemedPopup.Open(at, MenuItems(false), CurrentPalette(), look)`; one popup at a time (a
  second request closes the first). Delete `ContextMenuStrip currentMenu`.
- [ ] **Step 5: The tray opens the same popup.** In `BuildTray()` remove the `ContextMenuStrip`; `tray.MouseClick`:
  left keeps show/hide (Ruling 7), right opens `ThemedPopup.Open(Cursor.Position, MenuItems(true), …)`. From the tray
  "Prompt" shows the bot first when it is hidden (as today's "Open prompt"), and the footer's first button reads Show
  when the bot is hidden.
- [ ] **Step 6: The menu key.** `PanelWindow` gains `public event Action MenuKeyPressed` raised by the Apps key and
  Shift+F10 while the panel has focus; `App` opens the popup beside the bot's top-right.
- [ ] **Step 7: The preview window in the look.** `PreviewWindow` paints with `Shapes.Card` (title "PREVIEW · <name>"),
  square corners (no rounded `Region`), the state cells as small cards, `Ui.Mono` for labels. Nothing else changes.
- [ ] **Step 8: Run the checks for what this task touched.** The compile check (Expected: `compiled`), `claude plugin
  test .` and the runtime suite (Expected: PASS, unchanged).
- [ ] **Step 9: Walk-through on the practice bot** (Testing safely). Start it; then:
  - Right-click the bot: the popup is a dark card with a hard shadow, the crab and "Practice" with "resting" on top.
    Open Change bot, Assistant and Permissions by mouse; each shows today's items and chip. Do not click Assistant's or
    Permissions' items.
  - Keyboard only: Down through every row (separators skipped, focus outline visible), Right into Change bot, Left
    back, Esc closes. Run "Prompt" with Enter: the panel opens; right-click again: it reads "Close prompt".
  - Turn Play around off and on: `GET /v1/state` shows `config.profiles[0].play.on` change. Turn Show PC status on:
    `config.status.strip` is true.
  - Click elsewhere: the popup closes and the window in front keeps the front.
  - Right-click the practice tray icon: the same popup at the pointer; left-click hides and shows the bot.
  - Set the panel theme to light (`POST /v1/config/apply` `update` `appearance.theme: light`): popup and panel take the
    light column. Back to dark.
  - With a screen reader off, check names with Accessibility Insights only if it is already installed; otherwise read
    them back from the code. Stop the practice bot.

### Task 3: Add-on layers on Clawd, the headroom, and the new Customize window (Dress up, Bot, Panel)

**Repository:** `F:\claude mini-bot`. **Files:**
- Create: `runtime/overlay/Wardrobe.cs`, `runtime/overlay/CustomizeWindow.cs`
- Modify: `runtime/overlay/Clawd.cs`, `runtime/overlay/Painter.cs`, `runtime/overlay/App.cs`, `runtime/overlay/PreviewWindow.cs`,
  `runtime/overlay/Controls.cs` (receives `RoundField` and `NamePrompt`)
- Delete: `runtime/overlay/SettingsWindow.cs` (after moving `RoundField` and `NamePrompt`), `runtime/overlay/ThemedMenu.cs`
  (its last user, Customize's bot menu, uses `ThemedPopup`)

**Interfaces:**
- Consumes: Task 1's `GET /v1/wardrobe`, `state.look`, ops `wear`, `delete-addon`, `update` (with `play`); Task 2's
  `Palette`, `Shapes.Card`, `ThemedPopup`, `Ui.Sans`.
- Produces:
  ```csharp
  // Wardrobe.cs
  public class Addon { public string Id, Name, Slot; public Dictionary<char, Color> Palette; public string[] Art; public int AtX, AtY;
                       public int Width { get; } public int Height { get; } public static Addon From(Dictionary<string, object> raw); }
  public class ClipStep { public string Eyes = "open", Arms = "down", Feet = "both"; public int Lift, Lean, Ms; }
  public class Clip { public string Id; public List<ClipStep> Steps; public List<KeyValuePair<string[], int>> Pictures; public static Clip From(Dictionary<string, object> raw); }
  public class Step { public string Do, Clip, To, Text; public int Times = 1, Ms; }
  public class MoveDef { public string Id, Name, Trigger; public bool On = true, BuiltIn; public Clip Own; public List<Step> Steps; public static MoveDef From(Dictionary<string, object> raw, bool builtIn); }
  public static class Wardrobe { public static List<Addon> Addons; public static Dictionary<string, Clip> Clips; public static List<MoveDef> Habits;
                                 public static bool Loaded; public static void Load(Dictionary<string, object> reply);
                                 public static List<Addon> Worn(Dictionary<string, object> look); }   // cached by JSON text, like Sprite.From
  // Painter.cs
  public class Look { /* existing, plus: */ public List<Addon> Worn = new List<Addon>(); public PoseOverride Override; }   // PoseOverride: Task 4
  public static class Painter { public const int HeadroomRows = 9, SideCells = 4; public static int PadX(int s); public static int PadTop(int s); }
  // Clawd.cs
  public static void Draw(Graphics g, float x0, float y0, float s, Look look, string phase, bool listening, double t);  // same signature, now draws look.Worn
  // CustomizeWindow.cs
  public class CustomizeWindow : Form {
      public CustomizeWindow(Api api, Action<Dictionary<string, object>> stateChanged, Action<string> askClaude);
      public void LoadState(Dictionary<string, object> st, bool force);
      public void ShowTab(string tab);      // "dress" | "moves" | "bot" | "panel"
  }
  ```
  `Look.ArtKey` gains the worn ids, so a change of clothes redraws.

- [ ] **Step 1: Write `Wardrobe.cs`.** Parsing only, no checking beyond what drawing needs (the runtime checked it); a
  piece that cannot be drawn is skipped. `App` loads `GET /v1/wardrobe` on the first `Refresh` that succeeds and again
  on the next one if it failed; `Loaded` says whether it has.
- [ ] **Step 2: Draw add-ons in `Clawd.Draw`.** After the body, eyes, mouth, arms and legs, draw each `look.Worn` item in
  slot order head, eyes, neck, hand, feet, cell by cell with `SmoothingMode.None`, by the anchors in Global
  Constraints: head/eyes/neck from (0, `dy`) minus the hop's lift (a squash lowers them; a glance does not move them);
  hand from (21, right arm's row + `dy`); feet once on each leg that is drawn in the pose. Only for `Avatar == "clawd"`
  (a custom bot, or an old character, draws nothing worn). Not one cell of the crab changes: the walk-through compares
  a bare Clawd before and after.
- [ ] **Step 3: The headroom (Ruling 4).** `PadTop(s)` becomes `Math.Max((int)(s * 0.30f), HeadroomRows * (s / 24))`
  and `PadX(s)` `Math.Max((int)(s * 0.14f), SideCells * (s / 24))` for every look, so the window is the same with or
  without a hat. `PlaceBot` is unchanged: the anchors measure from the window's edges, so Clawd's feet stay where they
  were for corner anchors. `RenderIcon` fits the worn items inside the tile.
- [ ] **Step 4: Feed the look.** `App.LookOf(profile)` also sets `Worn = Wardrobe.Worn(Json.Obj(st, "look"))` when the
  avatar is `clawd`. `PreviewWindow.SetBot` keeps the designed profile's look (a designed bot wears nothing).
- [ ] **Step 5: Write `CustomizeWindow.cs`** in the look (cards, title bars, the hard shadow, `Ui.Sans`/`Ui.Mono`), a
  tab strip of four outlined tabs (`AccessibleRole.PageTab`, Ctrl+Tab and Ctrl+Shift+Tab move between them), a bot
  picker on top (`ThemedPopup` for its list; New and Delete as today, with today's confirmation sentence). Esc closes.
  - **Dress up** (`ShowTab("dress")`): a large live Clawd on the left (the active bot's look, moving as on the screen);
    on the right five rows, one per slot, labelled Head, Eyes, Neck, Feet, Hand, each a row of square tiles: "None",
    the built-in items, then the person's own (each own tile has a small delete button, `AccessibleName` "Delete <name>",
    with a confirmation). A tile is a button (`AccessibleName` "<item name>, <slot>", selected state announced through
    `AccessibleDescription` "worn"). Clicking a tile sends `Op("wear", "slot", slot, "id", id)` at once (Ruling 1); the
    preview and the real bot change on the next state. A button "Describe a new one…" calls `askClaude` (wired in Task
    6; until then it is hidden). For a bot that is not Clawd the rows are replaced by its own picture and the line
    "This bot has its own look. Add-ons are for the crab." with a button "Switch to the crab" (`update` `avatar: clawd`;
    its sprite is kept, as today).
  - **Bot** (`"bot"`): Name, Size, Animation, Position, Opacity, Tone and Notes (Ruling 2), and "Design a whole new
    bot…" (calls `askClaude` with `"Design a Mini Bot for me: "` and the text the person types in a `NamePrompt`; hidden
    until Task 6 wires `askClaude`). Save and Cancel as today; the unsaved-changes question as today.
  - **Panel** (`"panel"`): Panel theme, Long replies, Reset the chat panel, and the five shortcuts read-only with "Change
    them with /mini-bot set." Save and Cancel shared with Bot.
  - **Moves**: the tab is present and disabled with the text "Arrives with the move player." until Task 4.
  No Avatar, Skin or Accent row anywhere.
- [ ] **Step 6: Swap the windows in `App.cs`.** `OpenSettings()` opens `CustomizeWindow` on "bot"; the menu's "Dress
  up…" on "dress"; `settings.LoadState(st, false)` on a new revision as today. Move `RoundField` and `NamePrompt` into
  `Controls.cs`; delete `SettingsWindow.cs` and `ThemedMenu.cs`.
- [ ] **Step 7: Run the checks for what this task touched.** The compile check, `claude plugin test .`, the runtime
  suite. Expected: `compiled`, PASS.
- [ ] **Step 8: Walk-through on the practice bot** (wear things with `POST /v1/config/apply` `{ "op": "wear", … }` or
  the Dress up tiles):
  - Bare Clawd before and after this task, at medium: the same picture cell for cell (a screenshot of the practice
    window each time, compared side by side).
  - Each of the 13 built-in add-ons worn alone, with the practice bot's `animation.idle` set to `lively` (its loop has
    the blink, the glance, the wink, the arms up and one-up, and the hop): hats rise with the hop, glasses stay when
    the eyes glance, the mug goes up with the arm. Feet items on legs that are down, and the working and thinking
    poses, are checked in Task 6's add-on preview (its six state cells) and recorded there.
  - Headphones and glasses together: both drawn, glasses over the headphones' band where they meet.
  - The wizard hat at size small, at 100% and at 150% display scaling (Windows Settings > Display on the builder's own
    session is a change to the owner's PC: do not change it; instead start the practice bot with size small and check
    100%, and record that 150% was checked by arithmetic: `Ui.Px` keeps whole cells). Nothing is cut off, the name label
    is where it was, and the bot did not move when the hat went on.
  - Customize by keyboard only: Ctrl+Tab through the tabs, Tab through the tiles, Space wears one, Esc closes.
  - A practice bot with `avatar: blob`: the Dress up tab shows the "own look" line and "Switch to the crab".

### Task 4: The move player, places, the order of who wins, built-in idle habits, and the Moves tab

**Repository:** `F:\claude mini-bot`. **Files:**
- Create: `runtime/overlay/Places.cs`, `runtime/overlay/MovePlayer.cs`, `runtime/overlay/StageView.cs`,
  `runtime/overlay/Bubble.cs`
- Modify: `runtime/overlay/Native.cs`, `runtime/overlay/Clawd.cs`, `runtime/overlay/Sprite.cs`, `runtime/overlay/Painter.cs`,
  `runtime/overlay/App.cs`, `runtime/overlay/CustomizeWindow.cs` (Moves tab)

**Interfaces:**
- Consumes: Task 3's `Wardrobe`, `MoveDef`, `Clip`, `Step`, `Look.Override`; Task 1's ops `switch-move`,
  `delete-move`, `update` with `play.often`, settings `status.react`.
- Produces:
  ```csharp
  // Painter.cs
  public class PoseOverride { public string Eyes = "open", Arms = "down", Feet = "both"; public int Lift, Lean; public string Held; }  // Held: sit|hang|peek|nap|wave|null
  // Places.cs
  public interface IStage { Point Home { get; } Point? Find(string place, Size bot, out IntPtr standingOn); Point? Follow(IntPtr standingOn, Point now); bool StillThere(IntPtr standingOn); }
  public class RealStage : IStage { public RealStage(Func<Point> home, Func<Rectangle[]> keepClear); }
  public static class Places { public static bool FullScreenInFront(); public static Rectangle Taskbar(Screen on); }
  // MovePlayer.cs
  public enum Tier { Blocked, Claude, Reaction, Idle, None }
  public class PlayContext { public Tier Wanted; public string ClaudeTrigger; public bool PanelOpen, Dragging, Reduced, PlayOn, Locked, FullScreen, LowBattery, IsClawd; public string Often; }
  public class MovePlayer {
      public MovePlayer(IStage stage);
      public bool IsAway { get; }                  // anywhere but home
      public PoseOverride Pose { get; }            // null: the standard pose
      public Point? Location { get; }              // where the bot window should be; null: home
      public string Saying { get; }                // the bubble's text, or null
      public event Action<string> WindowGone;      // the window Mini stood on closed or was minimized
      public void Tick(DateTime now, PlayContext c, List<MoveDef> moves);
      public void PlayReaction(MoveDef move, int reading);
      public void Preview(MoveDef move);            // used by StageView: plays once, then loops
      public void GoHomeNow();
  }
  // StageView.cs
  public class StageView : Control { public void Play(MoveDef move, Look look); public void Stop(); }   // a mock desktop: one window, a taskbar
  // Bubble.cs
  public class Bubble : NoActivateForm { public void Say(string text, Rectangle bot, Palette p); public void Clear(); }
  ```
  Native gains: `IsZoomed`, `IsWindow`, `GetWindowLong` (`GWL_EXSTYLE`, `GWL_STYLE`), `GetGUIThreadInfo` (caret),
  `SHQueryUserNotificationState`, `SHAppBarMessage` (`ABM_GETTASKBARPOS`), `SystemParametersInfo`
  (`SPI_GETCLIENTAREAANIMATION`), `GetTickCount64`.

**Who wins, each `Tick` (App computes `PlayContext.Wanted`, the player obeys):**

1. **Blocked** — listening, a card in the panel (`cardId != null`), a control question, computer control not off,
   phase `error`, a pointed spot (`pointUntil` in the future). The player stops at once and the bot is home in the
   standard pose. In `hands.Pointed`, `player.GoHomeNow()` runs before `ShowPoint`, so `botHome` is home.
2. **Claude** — phase `sending`/`thinking` → `thinking`, `working` → `working`, `completed` → `done`. Mini is home; an
   on move of this bot whose trigger matches plays its clip on the spot (looping; `done` once); else the standard pose.
   The panel's words are untouched.
3. **Reaction** — a PC reaction (Task 5 feeds it; this task plays it through `PlayReaction`).
4. **Idle** — a random on idle habit (built-ins not in `play.off`, and the bot's own), when How often says.

Something higher starting stops what plays and the bot jumps home (no walk). **Nothing runs** when: reduced motion
(the bot's setting, or Windows' animation effects off), Play around off, a full-screen window in front
(`SHQueryUserNotificationState` busy, D3D full screen or presentation mode, or the front window covers its whole
monitor), the session locked, a drag on the bot, the first 60 s. **Idle only pauses** while the prompt panel is open
or the battery is below 20% (reactions then play at home: walk steps are skipped).

- [ ] **Step 1: Add the Native calls** listed above.
- [ ] **Step 2: Write `Places.cs`.** Windows are read only when `Find`, `Follow` or `StillThere` is called, never more
  than 4 times a second (a cached list younger than 250 ms is reused). A window counts when it is visible, not
  iconic, not cloaked, has a caption (`WS_CAPTION`), is not a tool window, is not this process's, is at least 200 × 120,
  and is not maximized (`IsZoomed`: it has no top edge; the taskbar is used). Rectangles from
  `DWMWA_EXTENDED_FRAME_BOUNDS`; order from `EnumWindows` (front first). Nothing else is read (no titles, no pixels).
  A spot on a window's top edge is usable when the bot's whole window placed there (feet on the edge) intersects no
  window in front of that one, lies inside the work area of the monitor that holds home, stays clear of the right-hand
  `Ui.Px(150)` of the edge (the caption buttons), and touches none of `keepClear()`: the prompt panel, the preview, the
  status strip and panel, the caret's rectangle grown by `Ui.Px(120)`, and the pointer grown by `Ui.Px(80)`. Places:
  `taskbar` — feet on the work area's bottom edge of that monitor, anywhere along it (if the taskbar is not at the
  bottom or hides itself, still the work area's bottom); `window-top` — a random usable spot on a random usable edge;
  `screen-edge` — the left or right edge of the work area at the bot's current height, half the body showing;
  `cursor` — `Ui.Px(80)`–`Ui.Px(160)` beside the pointer, never under it; `home`. `Follow` moves a standing bot with its
  window (a dragged window carries Mini); `StillThere` is false when the window is gone, minimized or hidden.
- [ ] **Step 3: Write `MovePlayer.cs`.** Steps run in order; `play` runs the clip (Clawd: each step's pose for its `ms`;
  a sprite bot: each picture for its `ms`; a Clawd clip on a bot that is not Clawd: the resting picture moved by each
  step's lift and lean) `times` times; `walk` glides the window to the place with the feet alternating (speed and step
  rate the builder's; turning to face the way it goes by a lean of 1); a place that cannot be found skips the step;
  `sit`, `hang`, `peek`, `nap`, `wave` set `Pose.Held` for `ms` (on a bot that is not Clawd: `sit`, `wave` the resting
  picture, `nap` the blink picture, `hang` and `peek` skipped); `look-at-cursor` turns the eyes left or right toward the
  pointer for `ms`; `say` shows the bubble for 4 s while the next steps go on; `wait` holds; `home` walks home. The end
  of a habit walks home. While standing on a window, `Follow` keeps the bot on it; when `StillThere` turns false,
  `WindowGone` is raised once and the bot falls straight down to the taskbar (the fall is the builder's).
- [ ] **Step 4: Held poses and the override in `Clawd.cs` and `Sprite.cs`.** `PoseFor` returns the override's parts
  when `look.Override` is set (lift and lean move every cell, add-ons included); the held poses `sit` (legs over the
  edge), `hang` (arms up, body below the edge), `peek` (half the crab drawn, the rest clipped by the edge's side),
  `nap` (eyes closed, a slow squash), `wave` (one-up and up in turn) are drawn from the existing parts; their pixels
  are the builder's. `Painter.IsAnimated` is true while an override is set.
- [ ] **Step 5: Wire it in `App.cs`.** A `MovePlayer` over `RealStage(() => homeLocation, KeepClear)` where home is the
  location `PlaceBot` gives. In `Tick`: build `PlayContext`, `player.Tick(...)`, then `bot.Look.Override =
  player.Pose`, move `bot.Location` to `player.Location ?? home` (never saved: only `Dragged` saves a position), and
  the bubble. `bot.Clicked`: when `player.IsAway`, `player.GoHomeNow()` and nothing else opens; otherwise
  `TogglePanel()`. `bot.Dragged`: the player stops and the drop place is the new home (saved as today). How often:
  the next idle habit is due at a random time in the span for `play.often` (Global Constraints > Timings).
- [ ] **Step 6: Write `StageView.cs` and `Bubble.cs`.** `StageView` is a small mock desktop in the look (a dark ground,
  one outlined window, a taskbar strip) with a `MovePlayer` over a mock `IStage` whose places map to it; Clawd is drawn
  at a small cell size. `Bubble` is a `NoActivateForm` card with the text in `Ui.Sans`, placed above the bot (below if
  no room), never over the badge's strip at the top of the primary work area.
- [ ] **Step 7: The Moves tab in `CustomizeWindow`.** Three groups, "Resting", "While Claude works", "My PC", each move
  a row: name, its trigger in plain words, a switch (`switch-move`, at once, Ruling 1), a play button (plays it in a
  `StageView` at the top of the tab), and delete for the person's own (`delete-move`, after "Delete <name>?"). Below:
  "Teach a move…" (hidden until Task 6), Play around (switch), How often (rarely / sometimes / often), React to my PC
  (switch, `status.react`). Rows are focusable with accessible names "<name>, <when>, on|off".
- [ ] **Step 8: Run the checks for what this task touched.** Compile check, `claude plugin test .`, runtime suite.
  Expected: `compiled`, PASS.
- [ ] **Step 9: Walk-through on the practice bot** (set `play.often` to `often` with `POST /v1/config/apply`):
  - Over a few minutes with a few ordinary windows open: Mini walks the taskbar, sits on a window's top, hangs from a
    title bar, peeks from a screen edge, naps, watches the pointer; never on a maximized window, never on the caption
    buttons, never on the practice panel, never under the pointer; drag a window it sits on: it rides along; close it:
    it falls to the taskbar (and `window-gone` would fire: Task 5 plays its reaction).
  - Click Mini while it is away: it is home and nothing opened. Drag it while away: it stays where dropped.
  - Put up a practice card (`POST /v1/cards/ask` with two options, not answered): whatever played stops and Mini is
    home at once in the standard pose; the access badge, if shown, did not move. Let the card time out.
  - Open the prompt panel: idle habits pause. Play a full-screen video in a browser window: Mini stays home.
  - Turn the practice bot's reduced motion on: nothing moves. Turn Play around off: nothing moves.
  - Moves tab: play each built-in in the stage; switch one off and see it never chosen; Customize by keyboard.

### Task 5: Sensors, the PC triggers and built-in reactions, the strip, and the status panel

**Repository:** `F:\claude mini-bot`. **Files:**
- Create: `runtime/overlay/Sensors.cs`, `runtime/overlay/PcTriggers.cs`, `runtime/overlay/StatusStrip.cs`,
  `runtime/overlay/StatusPanel.cs`
- Modify: `runtime/overlay/Native.cs` (`GlobalMemoryStatusEx`), `runtime/overlay/App.cs`

**Interfaces:**
- Consumes: Task 4's `MovePlayer.PlayReaction`, `WindowGone`; Task 1's `status.strip`, `status.react`, the built-in
  reactions in `Wardrobe.Habits`; Task 2's popup toggle "Show PC status".
- Produces:
  ```csharp
  public class Readings { public double? Cpu, Memory, Gpu, Vram, SystemC, GpuC, DriveUsed; public double? MemUsedGb, MemTotalGb, VramUsedGb, VramTotalGb, DriveFreeGb;
                          public int? Battery; public bool? Charging, Online; public TimeSpan Up; public DateTime At; }
  public class Sensors : IDisposable { public Readings Last { get; } public void Read(bool full, bool wantHelper); }   // full: graphics counters too
  public class PcTriggers { public List<KeyValuePair<string, int>> Check(Readings r, DateTime now); public void Unlocked(); public void WindowGone(); }
  public class StatusStrip : NoActivateForm { public event Action Clicked; public void Show(Readings r, Rectangle bot, Rectangle work, Palette p); }
  public class StatusPanel : Form { public StatusPanel(Palette p); public void Push(Readings r, Look mini); }   // history in memory only
  ```

**Where each reading comes from** (an ordinary user, no driver, no administrator):

| Reading | Source | Absent when |
|---|---|---|
| Processor | `PerformanceCounter("Processor Information", "% Processor Utility", "_Total")`, else `("Processor", "% Processor Time", "_Total")` | neither category exists |
| Memory | `GlobalMemoryStatusEx` (load, total, available) | never |
| Graphics | `"GPU Engine"` `"Utilization Percentage"`, instances ending `engtype_3D`, summed per adapter, the highest adapter, capped at 100; instance list refreshed every 10 s; read only while the strip or panel shows | no category or no instance |
| VRAM | `"GPU Adapter Memory"` `"Dedicated Usage"` (the highest adapter) for used; `nvidia-smi` `memory.total` for the total | used: no category; % and total: no `nvidia-smi` |
| Graphics °C | `nvidia-smi` `temperature.gpu` | no `nvidia-smi` |
| System °C | `"Thermal Zone Information"` `"High Precision Temperature"` (tenths of kelvin), else `"Temperature"` (kelvin); the highest zone, minus 273.15 | no zone, or the value outside 1–120 °C |
| Drive | `DriveInfo(Path.GetPathRoot(Environment.SystemDirectory))` | never |
| Battery | `SystemInformation.PowerStatus` | `NoSystemBattery` |
| Network | any interface that is Up, not loopback or tunnel, with a gateway address (`NetworkInterface`) | never (connected or not) |
| Up | `GetTickCount64` | never |

`nvidia-smi` is found only at `%ProgramFiles%\NVIDIA Corporation\NVSMI\nvidia-smi.exe` or
`%SystemRoot%\System32\nvidia-smi.exe`, run with `--query-gpu=temperature.gpu,memory.used,memory.total
--format=csv,noheader,nounits`, `UseShellExecute = false`, `CreateNoWindow = true`, output redirected, killed after
3 s; never through a shell, never more than once every 5 s, only while the panel is open or a `hot` reaction is on.
Counters are created on first need and disposed when both switches are off.

- [ ] **Step 1: Write `Sensors.cs`** by the table. Each reading in its own `try`; a failure makes that reading absent
  for this round, never a guess.
- [ ] **Step 2: Write `PcTriggers.cs`.** The thresholds of Global Constraints; each trigger remembers whether it was
  true; a level trigger fires on false → true; `battery-low` fires at ≤ 20% and again at ≤ 10% and re-arms when charging
  or above 20%; `cpu-busy` needs every reading of the last 30 s at ≥ 90%; `charger-in`/`charger-out` and
  `network-lost`/`network-back` on a change; `welcome-back` from `Unlocked()`; `window-gone` from `WindowGone()`;
  `late-night` once a night between 01:00 and 05:00 while unlocked. Nothing fires in the first 60 s; level triggers that
  are true then fire once. The number each passes on: battery %, processor %, memory %, the hotter °C, drive free %.
- [ ] **Step 3: Wire reactions in `App.cs`.** Readings every 2 s while the strip or panel shows, every 15 s while
  React to my PC is on, none otherwise (the timer stops). A fired trigger picks the bot's own on move for it, else the
  built-in `react-<trigger>` unless switched off. At most one reaction a minute; while something higher plays or the
  minute is not up, the latest of each trigger is held and plays when Mini is free if it is still true and ≤ 10 minutes
  old, else it is dropped. `OnSessionSwitch` unlock → `triggers.Unlocked()`; `player.WindowGone` → `triggers.WindowGone()`.
  `{n}` in a built-in `say` is replaced with the number.
- [ ] **Step 4: Write `StatusStrip.cs`.** A small card on the side of the bot with room (right, else left), at home's
  height; text `CPU 23%  ·  RAM 61%  ·  77°C` with numbers in `Ui.Mono`; the temperature is the hotter of System and
  Graphics, left out when neither is there; a missing reading's part is left out; a number turns warn at ≥ 80% / ≥ 80 °C
  and danger at ≥ 90% / ≥ 85 °C. It stays beside home while Mini walks. A click opens the panel.
  `AccessibleName` "PC status: processor 23 percent, memory 61 percent, 77 degrees".
- [ ] **Step 5: Write `StatusPanel.cs`.** About 420 × 520 at 100% (`Ui.Px`), movable by its title bar, `TopMost`,
  Esc and ✕ close it, nothing else is a button. Cards with the hard shadow and title bars as in the design's drawing:
  PROCESSOR, MEMORY (`%` and `9.7/16 GB`), GRAPHICS, VRAM (`%` and `0.2/4 GB`, or "not available" for the part that is
  absent), TEMPERATURE (`System 77°C`, `Graphics 60°C`; never "CPU"), DRIVE (`71% used`, GB free), BATTERY (`84%` and a
  charging mark), NETWORK (Connected / Not connected); a missing reading reads "not available". The first four have a
  stepped line of the last 60 s (30 readings at 2 s, in memory, gone when the panel closes). A footer: `Up 3 h 12 min`
  and `Updated just now` (or "Updated 4 s ago"). A small Mini in the title bar wears the reaction of the moment (the
  `fan` clip while `hot` is true).
- [ ] **Step 6: The toggles.** The popup's "Show PC status" (and the tray's, the same popup) flips `status.strip`; the
  strip shows or goes on the next state. Practice only: when `MINI_BOT_PRACTICE` is `1` in the overlay's environment,
  the popup's last row is a submenu "Practice: fire a trigger ▸" listing the twelve PC triggers; choosing one goes
  through `PcTriggers` exactly as a real reading would (so the one-a-minute rule applies). Without the variable the row
  does not exist.
- [ ] **Step 7: Run the checks for what this task touched.** Compile check, `claude plugin test .`, runtime suite.
  Expected: `compiled`, PASS.
- [ ] **Step 8: Walk-through on the practice bot** (`MINI_BOT_PRACTICE=1`):
  - Show PC status: the strip shows the processor, memory and a temperature if this PC has one; compare with Task
    Manager's Performance view (within a few points). Open the panel: every card filled or "not available"; the lines
    step every 2 s; Esc closes; reopen: the history starts again.
  - Fire each trigger from the practice submenu: the matching built-in reaction plays (battery-low droops and says
    "Battery at …%"); fire two within a minute: the second waits and plays after the minute, or is dropped if it was
    fired as no longer true; none plays twice in a minute.
  - Turn the strip off and React to my PC off: Task Manager shows the overlay's processor use falling to what it was
    before this task, and no `nvidia-smi` process appears.
  - The real charger, Wi-Fi and lock checks are the owner's (Ruling 8).

### Task 6: Teaching in words: `design_move`, `design_addon`, `/mini-bot teach`, the Teach window, the preview, the skill

**Repository:** `F:\claude mini-bot`. **Files:**
- Modify: `hooks/lib/computer.ts` (two tools, `get_bot`'s text), `hooks/lib/assistant.ts` (`teachCommand`),
  `hooks/lib/commands.ts` (`case 'teach'`, `HELP`), `hooks/lib/catalog.ts` (`OWN`), `hooks/lib/bridge.ts` (labels),
  `runtime/lib/runtime.mjs` (two routes), `runtime/lib/keeper.mjs` (one instruction), `runtime/overlay/App.cs`,
  `runtime/overlay/PreviewWindow.cs`, `runtime/overlay/CustomizeWindow.cs` (wire `askClaude`), `skills/design-bot/SKILL.md`
- Create: `runtime/overlay/TeachWindow.cs`
- Test (cases added): `runtime/test/features.test.mjs`

**Interfaces:**
- Consumes: Task 1's `designMove`, `adoptMove`, `designAddon`, `adoptAddon`; Task 4's `StageView`; Task 3's
  `CustomizeWindow`.
- Produces:
  ```ts
  // runtime: POST /v1/moves/design  body: designMove's spec + about?  -> { ticket }   (card kind 'move-preview', preview: { move, profile })
  //          POST /v1/addons/design body: designAddon's spec + about? -> { ticket }   (card kind 'addon-preview', preview: { addon, profile })
  // hooks/lib/computer.ts: TOOLS gains { name: 'design_move' } and { name: 'design_addon' }; const MIN_ALIVE_VERSION = 9
  // hooks/lib/assistant.ts
  export async function teachCommand($: Engine, args: string[]): Promise<string>
  ```
  ```csharp
  public enum TeachKind { Move, Addon }
  public class TeachWindow : Form { public TeachWindow(Palette p, TeachKind kind, Action<string> send); }
  public class PreviewWindow { /* plus */ public void SetMove(Look bot, MoveDef move, Palette p, string name); public void SetAddon(Look botWearingIt, Palette p, string name); }
  ```

- [ ] **Step 1: Write the failing cases** in `runtime/test/features.test.mjs` (checkers over the skill's text):
  `test('the move examples in the design skill are moves the bot accepts')` — every ```` ```json ```` block after the
  heading `## Teaching a move` parses and passes `designMove(normalizeConfig(undefined), example)` with no error; and
  `test('the add-on example in the design skill is an add-on the crab accepts')` — the block after `## An add-on`
  passes `designAddon`. Run the runtime suite: Expected FAIL (no such headings).
- [ ] **Step 2: The routes in `runtime.mjs`.** Both as `POST /v1/bots/design` is: 409 when the overlay is not
  attached; `designMove`/`designAddon` errors → 400 with the sentence; `cards.dismiss` of the same kind; a card with
  `text` "Here is <name>, the move for when <trigger in plain words>." (or "Here is <name> for <slot>, on <bot>.") plus
  `about`, then "Use it?"; options Use it / Try again / Cancel; `PREVIEW_WAIT_MS`; only `use` calls
  `adoptMove`/`adoptAddon` and `setConfig`. Both are PC-only (add to `PC_ONLY_ROUTES`); `MAX_BODY_BY_ROUTE` 256 KiB each.
- [ ] **Step 3: The tools in `computer.ts`.** `design_move` (input: `bot?`, `name`, `about?`, `replace?`, `clip?`,
  `habit`), `design_addon` (input: `bot?`, `name`, `about?`, `replace?`, `slot`, `palette`, `art`, `at`). Descriptions
  state the vocabulary in short (triggers, steps, places, the limits of Global Constraints), that nothing changes until
  the person presses Use it in the bot, that the move or add-on is refused with the exact fault to fix, and "Load the
  mini-bot:design-bot skill first if you have it." Served like `serveDesign` (the answer texts for use, again, timeout,
  no), with `MIN_ALIVE_VERSION = 9`: an older companion → "The Mini Bot running now is older and cannot do that. The
  person can run /mini-bot stop, then /mini-bot start." Subagents get `MAIN_ONLY` as every tool here. Not in
  `SHARED_TOOLS`: the phone never registers them. `describeBot` (for `get_bot`) adds one line listing the bot's own
  moves (name, trigger) and add-ons (name, slot), and what it is wearing. `bridge.ts`: `design_move: 'Showing you the
  new move'`, `design_addon: 'Showing you the new add-on'`.
- [ ] **Step 4: `/mini-bot teach`.** `teachCommand` mirrors `designCommand`: no words → "Say what Mini should do and
  when, for example: /mini-bot teach moonwalk along the taskbar when you're bored."; otherwise it submits "Teach my Mini
  Bot a move: <words>\n\n(Use the mini-bot:design-bot skill if you have it, then the design_move tool, and show me the
  preview. Decide the details yourself rather than asking me first.)" and returns "Claude is working out the move. A
  preview comes up beside the bot: press Use it there, or Try again." `commands.ts`: `case 'teach': return
  teachCommand($, args)`; `HELP` gains `/mini-bot teach <words>       teach Mini a move, e.g. teach moonwalk when you're bored`
  and its `set` example becomes `set size large` (Ruling 6). `catalog.ts` `OWN` gains `{ name: 'mini-bot teach',
  description: 'Teach Mini a move, e.g. teach moonwalk when bored', source: 'bot', takesArgs: true }`.
- [ ] **Step 5: `keeper.mjs`.** After the `design_bot` line of Mini's own instructions: "- When they want Mini to do
  something when it is idle, while you work, or when something happens on the PC, design_move makes it and shows them
  a preview; a hat, glasses or something for the crab to hold comes from design_addon." (An instructions file that
  already exists is the owner's and is not rewritten; only a new one gets the line.)
- [ ] **Step 6: `TeachWindow.cs`.** A small themed window. Move: one line **When** `[it's resting ▾]` **Mini should**
  `[______________]` (the trigger list in plain words: "it's resting", "Claude is thinking", "Claude is working",
  "Claude is done", "the battery is low", "the charger goes in", "the charger comes out", "the processor is busy",
  "memory is nearly full", "the PC is hot", "the drive is nearly full", "the network drops", "the network is back", "I
  come back to the PC", "it's late at night", "the window it sits on goes"), three example sentences as buttons that
  fill the box ("moonwalk along the taskbar", "do a little dance and wave", "stretch and yawn"), Send and Cancel. Addon:
  **For the** `[head ▾]` **make** `[______________]`, examples "a red pirate hat", "round blue glasses", "a tiny
  umbrella". Send builds the prompt of Step 4 (or "Make an add-on for my Mini Bot's <slot>: <words> … design_addon …")
  and calls `send`, which is `App.Send(text, "text")`. Enter sends, Esc cancels, every control named.
- [ ] **Step 7: The preview.** In `App.ApplyControl`, a card whose `preview.move` is set → `preview.SetMove(...)`
  (the bot's look and a `StageView` playing the move in a loop on the mock desktop, with the trigger in plain words
  under it); `preview.addon` → `preview.SetAddon(...)` (the six state cells with Clawd wearing it). The hint line stays
  "Nothing has changed yet. Answer in the bot's panel." (Ruling 3). The popup's "Teach a move…", the Moves tab's
  button, Dress up's "Describe a new one…" and the Bot tab's "Design a whole new bot…" are shown and open the windows.
- [ ] **Step 8: The skill.** After "A complete example", add: `## Mini's moves` (the three words clip, habit, move;
  the triggers and steps tables; places; the order of who wins in two sentences; the limits; that thinking, working and
  done take one `play` step; that a move cannot click, type, read, open or run anything and none should be attempted),
  `## Teaching a move` (two worked examples, each a request in the person's words then the ```` ```json ```` the tool
  takes: "moonwalk along the taskbar when you're bored" (idle, own clip, walk, play, home) and "fan yourself when
  Claude is working" (working, one `play` of the own clip)), `## An add-on` (slots, anchors in a sentence each,
  headroom, 8 colours, 28 × 21, one ```` ```json ```` example of a red pirate hat), and to "Things the bot cannot be"
  the line that notes stay character, never instructions, for moves' `say` texts too. The skill's `description` gains
  "teach Mini a move", "give the crab a hat". The bot example stays the first ```` ```json ```` block.
- [ ] **Step 9: Run the checks for what this task touched.** `claude plugin validate .`, `claude plugin test .`, the
  runtime suite (the Step 1 cases now PASS), `tsc -p .`, the compile check.
- [ ] **Step 10: Walk-through on the practice bot.** `POST /v1/moves/design` with the skill's moonwalk example: the
  preview comes up beside the bot with the mock desktop and Clawd moonwalking in a loop; the panel's card has Use it,
  Try again, Cancel (not pressed: it stays unanswered until the practice bot is shut down). A move with `lift: 4` →
  400 with `clip.steps[1].lift is a whole number from 0 to 3.` `POST /v1/addons/design` with the pirate hat: the six
  cells show Clawd wearing it in every state; do the same with the boots and the mug from the wardrobe's art (posted
  as add-ons named "Practice boots" and "Practice mug"): boots only on legs that are down while working, the mug going
  up and down with the arm. The popup's "Teach a move…": the window by keyboard (Tab, the trigger list, an example fills
  the box); Send in the practice bot is refused because no Claude session picks prompts up, and says so (nothing is
  sent anywhere).

### Task 7: Hub: the look on the device link

**Repository:** `F:\mini-hub`. **Files:**
- Modify: `protocol/src/link.ts`, `protocol/test/link.test.ts` (the kinds list), `core/src/connectors/mini.ts`,
  `core/src/link/phones.ts`, `core/src/hub.ts`, `docs/04-data-and-sync.md` (the frame), `docs/09-mini-bot-changes.md`
  (a short "Mini alive" note: the runtime's `look` and `/v1/wardrobe`, version 9)
- Create: `protocol/examples/link/valid/look.json`, `protocol/examples/link/invalid/look-too-many-colours.json`

**Interfaces:**
- Consumes: the runtime's `state.look` (Task 1's shape; this task needs only the shape, so it may start once Task 1's
  shapes are fixed, before Task 1 is built).
- Produces:
  ```ts
  // protocol/src/link.ts
  export const LOOK_LIMITS = { colours: 8, width: 28, height: 21, worn: 5, spriteMin: 8, spriteMax: 24, spriteColours: 16, spriteFrames: 3 } as const
  export const miniLook: z.ZodType<MiniLook>      // { avatar: string(1..20), skin: /^#[0-9a-f]{6}$/i, sprite?: …, worn: Addon[] (≤ 5, one per slot) }
  export type MiniLook = { avatar: string; skin: string; sprite?: { width: number; height: number; palette: Record<string, string>; frames: Record<string, string[][]> }; worn: LookAddon[] }
  export type LookAddon = { id: string; name: string; slot: 'head' | 'eyes' | 'neck' | 'feet' | 'hand'; palette: Record<string, string>; art: string[]; at: [number, number] }
  // frame: { t: 'look', look: MiniLook } added to linkFrame
  // core/src/connectors/mini.ts: MiniState gains look?: MiniLook
  // core/src/link/phones.ts: Deps gains look?: () => MiniLook | null; class Phones gains pushLook(): void
  ```

- [ ] **Step 1: Write the failing protocol cases.** `protocol/examples/link/valid/look.json` (a made-up Clawd wearing a
  cap: `{ "t": "look", "look": { "avatar": "clawd", "skin": "#d77757", "worn": [ { "id": "cap", … } ] } }`),
  `invalid/look-too-many-colours.json` (the same cap with nine colours); add `'look'` to the kinds list in
  `test('every kind of frame has a valid example')`. Run `npm test -w @minihub/protocol` — Expected: FAIL (`look` is no
  kind; the valid file is refused).
- [ ] **Step 2: The schema in `link.ts`.** `miniLook` checks what `checkAddon` and `checkSprite` check: palette size and
  hex values, keys one letter or digit, art rows 1–21 of equal length 1–28 using only palette keys and `.`, the slot,
  the placement rule of Global Constraints (a `superRefine`), at most one item per slot, `worn` empty unless
  `avatar === 'clawd'`, `sprite` present only for `custom` and within `LOOK_LIMITS`. Add `look` to `linkFrame`. A
  `look` frame arriving from a phone is valid to parse and ignored by the hub (`#frame` does nothing with it).
- [ ] **Step 3: Read the look in `mini.ts`.** In `read(raw)`: `const look = miniLook.safeParse(raw.look); if
  (look.success) next.look = look.data`. An invalid look is left out (the phone keeps its last good one).
- [ ] **Step 4: Send it in `phones.ts` and `hub.ts`.** `Phones` keeps `#sentLook = new Map<string, string>()`. In
  `#welcome`, after the `welcome` frame, when `look()` gives one, send `{ t: 'look', look }` and remember its JSON.
  `pushLook()`: for each linked `android` device, when the look's JSON differs from what was sent to it, send and
  remember. `#gone` forgets the device's entry, so a reconnection sends it again. With `look()` null nothing is sent
  (existing tests that count frames stay as they are). `hub.ts` passes `look: () => deps.mini.snapshot().look ?? null`
  and adds `deps.mini.onChange(() => phones.pushLook())`.
- [ ] **Step 5: The docs.** `docs/04-data-and-sync.md` lists the `look` frame (hub → phone, optional, on connect and on
  change, ignored by an older app); `docs/09-mini-bot-changes.md` gains the note.
- [ ] **Step 6: Run the checks for what this task touched.** `cd /f/mini-hub && npm run check && npm test`. Expected:
  PASS, including the new example cases.

### Task 8: Phone: Clawd with add-ons, sprite bots, the look store, no disc, the approval card

**Repository:** `F:\mini-hub\android`. **Files:**
- Create: `app/src/main/java/app/minihub/phone/overlay/MiniLook.kt`, `.../overlay/ClawdArt.kt`, `.../overlay/LookStore.kt`
- Modify: `.../link/Frames.kt`, `.../link/HubLink.kt`, `.../Phone.kt`, `.../MiniService.kt`, `.../overlay/SpriteView.kt`,
  `.../overlay/Overlay.kt`, `.../overlay/ApprovalCard.kt`, `app/build.gradle.kts` (`versionCode = 6`,
  `versionName = "0.5.1"`), `docs/08-android-app.md` (the floating bot), `app/src/test/java/app/minihub/phone/link/LinkTest.kt`
  (cases)

**Interfaces:**
- Consumes: Task 7's `look` frame and its example files (Task 8 runs after Task 7: `FramesTest` reads the examples).
- Produces:
  ```kotlin
  // overlay/MiniLook.kt
  data class AddonArt(val id: String, val name: String, val slot: String, val palette: Map<Char, Int>, val art: List<String>, val atX: Int, val atY: Int)
  data class SpriteArt(val width: Int, val height: Int, val palette: Map<Char, Int>, val frames: Map<String, List<List<String>>>)
  data class MiniLook(val avatar: String, val skin: Int, val sprite: SpriteArt?, val worn: List<AddonArt>)
  object LookCheck { fun read(o: JSONObject): MiniLook?; fun write(l: MiniLook): JSONObject }   // the limits of Global Constraints; null when anything fails
  // link/Frames.kt: data class Look(val look: MiniLook) : Frame;  "look" in parse and encode
  // link/HubLink.kt: constructor gains onLook: (MiniLook) -> Unit = {}; is Frame.Look -> onLook(f.look)
  // overlay/LookStore.kt
  class LookStore(private val prefs: Prefs) { fun load(): MiniLook?; fun save(look: MiniLook); fun onChange(fn: (MiniLook) -> Unit) }   // SharedPrefs "mini-look", key "json"
  // overlay/ClawdArt.kt
  object ClawdArt {
      data class Pose(val eyes: String, val arms: String, val feet: String, val hop: Boolean)
      fun pose(state: SpriteView.State, tick: Int, still: Boolean): Pose
      fun rowsAbove(look: MiniLook?): Int          // 0..6: what the worn items need
      fun cellFor(widthPx: Int, look: MiniLook?): Int   // largest whole pixels that fit 24 (or 28 with side items) cells
      fun draw(c: Canvas, look: MiniLook?, pose: Pose, left: Int, top: Int, cell: Int, p: Paint)
      fun drawSprite(c: Canvas, s: SpriteArt, state: SpriteView.State, tick: Int, still: Boolean, left: Int, top: Int, cell: Int, p: Paint)
  }
  // overlay/SpriteView.kt: var look: MiniLook?; var showTag: Boolean = true; fun wantedHeight(widthPx: Int): Int
  ```

- [ ] **Step 1: Write the failing frame cases** in `LinkTest.kt` `FramesTest`: the shared examples already cover
  `valid/look.json` and `invalid/look-too-many-colours.json` (run them: Expected FAIL, `look` unknown); add
  `aLookWithARowOfTheWrongLengthIsRefused`, `aLookWithTwoItemsInOneSlotIsRefused`, `aSpriteLookOutOfRangeIsRefused`
  (each asserting `Frames.parse(text) == null`), and `aLookIsTheSameAfterWritingAndReadingIt`. Run
  `./gradlew :app:testDebugUnitTest` — Expected: these FAIL.
- [ ] **Step 2: `MiniLook.kt` and `Frames.kt`.** `LookCheck.read` applies the same limits and placement rule as the
  protocol; colours parsed from `#rrggbb`. `Frames.parse` handles `"look"`; `encode` writes it. Run the tests: PASS.
- [ ] **Step 3: The store and the link.** `LookStore` over `SharedPrefs(app, "mini-look")` (the name `"look"` is the
  theme's); it re-checks what it loads and ignores what fails. `Phone.kt`: `val looks = LookStore(SharedPrefs(app,
  "mini-look"))`, `HubLink(..., onLook = { looks.save(it) })`. An invalid frame never reaches `onLook` (parse returns
  null and `else -> {}` drops it), so the last good look stays.
- [ ] **Step 4: `ClawdArt.kt`.** The shared description of Clawd (header comment, the table of Global Constraints),
  body colour from `look.skin` (plain Clawd before the first sync: `#d77757`), eyes `rgb(18,14,14)`, the shadow row;
  add-ons by the same anchors as `Clawd.cs`; sprite bots from their state pictures (resting, blink, listening, thinking,
  working; needs you and asleep use resting). Poses by state, the PC's: Idle blink and glance; Thinking eyes left, open,
  right, open every 500 ms; Working feet alternate every 150 ms and the right arm one-up every 300 ms; NeedsYou and
  Listening arms up; Asleep eyes closed. `still` gives the resting pose (Asleep keeps its closed eyes). Old characters
  draw as Clawd in their skin (Ruling 5). No clips, habits, walks or bubbles on the phone.
- [ ] **Step 5: `SpriteView.kt` and `Overlay.kt`.** No disc and no ring: the crab stands on its own shadow. `cell =
  ClawdArt.cellFor(width, look)`, the crab centred in what is left, drawn with `isFilterBitmap = false` and no
  scaling. Under it, a tag in the look (outlined, `Look.sans`): "needs you" in the accent for NeedsYou, a red outlined
  "listening" for Listening, "thinking", "working" and "asleep" as today's label; Asleep drawn at alpha 110. The ticker
  does not run when `Look.stillness(context)` is true. `wantedHeight(width)` = (rowsAbove + 16) × cell + the tag band;
  `Overlay` keeps the bubble 64 dp wide and sets its height from `wantedHeight`, re-laid out when the look changes.
  `MiniService` loads `looks.load()` at start, subscribes with `looks.onChange`, and calls `overlay.setLook(look)` (a new
  one-line function passing it to `sprite.look`). State handling in `MiniService` and `refreshSprite()` is unchanged.
- [ ] **Step 6: `ApprovalCard.kt`.** Its 40 dp `SpriteView` gets the stored look and `showTag = false`, in NeedsYou,
  drawn by the same code.
- [ ] **Step 7: The version and the doc.** `versionCode = 6`, `versionName = "0.5.1"`; `docs/08-android-app.md` says
  the floating bot is Clawd from the PC's look, with no movement on the phone.
- [ ] **Step 8: Run the checks for what this task touched.** `cd /f/mini-hub/android && ./gradlew
  :app:testDebugUnitTest :app:assembleRelease`. Expected: PASS and a release APK.
- [ ] **Step 9: What is checked on a phone** is the owner's (Owner steps), unless the controller has a phone connected
  and installs the APK with `adb install -r`: then, with the owner's consent and nothing typed into the phone, look at
  the crab in each state and with a cap worn on the PC.

### Task 9: Docs, versions, all checks, the builds, and the hand-over

Not a code task beyond fixes found here.

**Files:** `F:\claude mini-bot\.claude-plugin\plugin.json` (`"version": "0.9.1"`), `F:\claude mini-bot\README.md`;
in `F:\mini-hub`: `docs/superpowers/plans/2026-11-23-phone-control.md`, `2026-11-23-home-and-alexa.md`,
`2026-11-23-finishing.md`, this plan's ledger `.superpowers/sdd/2026-12-03-mini-alive/progress.md`.

- [ ] **Step 1: README.** A section "Mini plays" after the feature list: dress the crab (Dress up, or ask Claude for
  a new item), what Mini does when idle and when the PC reports something (it reacts, never fixes), Teach a move /
  `/mini-bot teach`, Play around and How often, Show PC status and the panel (what each reading is, that System is the
  board's sensor, that nothing leaves the PC and no reading is told to Claude), when moves never run. The feature list
  gains one line for each of the three. `/mini-bot teach` in the commands list.
- [ ] **Step 2: Versions.** `plugin.json` 0.9.1 (runtime `VERSION` 9 is Task 1's). In the later plans (they are not
  built yet; numbers only, nothing else changes):
  - `2026-11-23-phone-control.md`: "on top of Phase 4's 0.9.0" → "on top of 0.9.1 (the Mini alive side job)";
    `versionCode = 6` → `versionCode = 7` (versionName 0.6.0 stays); add one line under its Global Constraints: "This
    side job raised the runtime's `VERSION` to 9; this plan's raise makes it 10."
  - `2026-11-23-home-and-alexa.md`: "(expected 9)" → "(expected 11)".
  - `2026-11-23-finishing.md`: "Phone app 0.6.0 (`versionCode = 6`)" → "(`versionCode = 7`)"; every `versionCode = 7`
    → `versionCode = 8` (versionName 0.7.0 stays); "install … over 0.6.0" unchanged.
  If Phase 5 is built before this plan, do not make these edits: take the next free numbers instead (plugin 0.10.1,
  `versionCode` one above Phase 5's) and say so in the report.
- [ ] **Step 3: Run every check in Global Constraints**, in both repositories and the phone; all PASS, `compiled`.
  Run the secrets and personal-data search of `docs/03-security-and-permissions.md` > "Keeping the repository clean"
  over the tracked files of both repositories and look at every hit.
- [ ] **Step 4: Final review** of Tasks 1–8 against RF1–RF7 and the Global Constraints, by reading the diffs (the
  owner's working trees, not commits); one fix pass; record rulings, deferred minors and what was not checked on a real
  device in the ledger.
- [ ] **Step 5: The builds.** The installer: `export PATH="$HOME/.cargo/bin:$PATH" && cd /f/mini-hub && npm run
  build:shell` — Expected: an NSIS installer under `shell/src-tauri/target/release/bundle/nsis/`; not installed. The
  phone: the release APK from Task 8 under `android/app/build/outputs/apk/release/`; not installed by the builder.
- [ ] **Step 6: The last walk-through** on a practice bot, every item of "Checking before hand-over" in the design that
  a builder may do (Ruling 8): every old menu item reached by mouse and keyboard; each add-on on each pose; headphones
  and glasses; the largest hat at the smallest size; every trigger through the practice switch, none twice in a minute;
  a move refused for each kind of wrong value (the Task 1 sentences through `POST /v1/moves/design`); a practice card
  sends Mini home at once with the badge in place; a full-screen video keeps Mini home; the strip and panel on this PC,
  with "not available" where a reading is missing. Then stop the practice bot and delete its folder.
- [ ] **Step 7: The report**: what was built, the rulings as taken, what was verified on the owner's devices (nothing,
  unless the controller installed the APK) and what only by the checks and the practice bot.

## Owner steps

Only the owner does these.

1. **Commit both repositories** (`F:\claude mini-bot` at 0.9.1, `F:\mini-hub` with the hub, protocol, phone and docs
   changes), then **push the plugin**.
2. **Update the bot:** in Claude Code, `claude plugin update mini-bot`, then `/mini-bot stop` and `/mini-bot start`.
   A bot you once dragged may sit a few pixels off its old spot (Ruling 4); drag it back once.
3. **Install Mini Hub** from the new installer over the old one (the hub's version number stays 0.1.0; the new
   installer carries the look on the link).
4. **Install the phone app** 0.5.1 over 0.5.0: `adb install -r <the release APK>` (no `-g`), or by opening the file
   on the phone.
5. **Try on the PC:**
   - Right-click Mini: the new menu. Move through it with the arrow keys; open each submenu; Esc. Right-click the tray
     icon: the same menu.
   - Dress up…: put on a cap and glasses; the bot wears them at once. Ask Claude "give Mini a red pirate hat" and press
     Use it in the bot's panel.
   - `/mini-bot teach moonwalk along the taskbar when you're bored`: watch the preview; Use it. Turn Play around on
     (it is on by default) and leave the PC for a few minutes with some windows open.
   - Show PC status: compare the strip and the panel with Task Manager's Performance view.
   - Unplug the charger and plug it back; switch Wi-Fi off and on; lock and unlock the PC: Mini reacts once each, at
     most one a minute (Ruling 8).
   - Send a prompt while Mini is walking, answer a question card, open the microphone: Mini is home at once, and the
     red bar stays where it always is. Play a full-screen video: Mini stays put.
6. **Try on the phone** (with the hub running and the phone linked): the floating crab with no disc, in each state
   (resting, thinking, working, needs you, asleep, listening with the red "listening" tag); put the cap on the PC's bot
   and see the phone's crab wear it within a few seconds; turn on "remove animations" in the phone's settings: the
   crab stops moving.
7. **Tell the builder** anything that looks wrong; the rulings at the top can still be changed.
