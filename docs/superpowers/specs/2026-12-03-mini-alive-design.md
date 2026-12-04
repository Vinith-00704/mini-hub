# Mini alive: a crab that reacts, dresses up, shows the PC's status, and looks the same on the phone

Date: 2026-12-03. A side job, **not** part of Phases 5, 6 or 7 of `docs/10-build-plan.md`.

Two repositories are touched:

- `F:\claude mini-bot` — the Mini Bot plugin (the floating bot on the PC: `runtime/overlay/*.cs`, its settings in
  `shared/config.mjs`, its commands and tools in `hooks/`, the `design-bot` skill).
- `F:\mini-hub` — the hub (`core/`, `protocol/`) and the phone app (`android/`).

This document lives in `F:\mini-hub` because the plugin's marketplace ships the plugin's whole repository.

## Intent

The owner wants Mini to feel alive instead of "just dancing in one place", in their words "just for a gimmick...
something interesting, something funny". They saw a desktop toy (third-party snow apps for the Mac, with a small
plough that clears snow off windows) and want that kind of play for Mini, **without the snow**. They also find the
bot's right-click menu and its Customize window badly designed, and its choice of characters and colours "very
generic... very fake". And on the phone Mini "looks very bad... completely different from what we have in our PC".

## Decisions the owner made

- **No snow.** Mini "reacting to some small details on my PC".
- **React only.** When Mini notices something abnormal it reacts; it does **not** fix anything and does not offer to.
- **The default is the Claude crab** (Clawd). To customize, a person adds things to it, "a cap or a glass or a boot",
  "instead of changing the whole character".
- **Prompting stays the escape hatch.** A person who wants something else describes it in words: a whole bot (this
  exists: `/mini-bot design`), and now also what the bot does "when it is being idle, when it's working, and when it
  sees something abnormal in the PC". What they make is saved locally.
- **Make prompting an animation easier** than it is now.
- **The PC's status.** A toggle shows the basics next to Mini: memory, processor, temperature in °C, as percentages.
  Expanding it shows a fuller view "how we see it in task manager", in the Claude look. The owner named RAM, CPU,
  VRAM and temperature.
- **The right-click menu and the customization are redesigned in "our theme"** (the Claude look, see
  `2026-11-22-claude-look-design.md`).
- **Phone: look the same as the PC. No movement on the phone.** ("At least it should look as same as what we have in
  the PC.")

## Goals

1. On the PC, Mini leaves its spot when nothing is happening: it walks on the taskbar and on the tops of windows, sits,
   hangs, peeks, and reacts to a short list of things the PC itself reports.
2. A person dresses the crab from a wardrobe, or asks for a new item in words.
3. A person teaches Mini a move in one sentence, sees it played, and keeps it or tries again.
4. A person sees the PC's vital numbers beside Mini, and a fuller panel on a click.
5. The menu, the Customize window, the status panel and the previews look like one product with Mini Hub.
6. On the phone, the floating bot is the same crab, wearing the same things, in the same poses for the same states.

## Non-goals

- Snow, weather, or any other full-screen effect.
- Fixing or offering to fix what Mini notices.
- Roaming, tricks, PC-style reactions or the status panel on the phone.
- Telling Claude what the sensors read. The numbers are for the owner's eyes; no tool exposes them to a session.
- A list of processes, or ending a process. (The Performance view of a task manager, not its Processes view.)
- Exact per-core processor temperature. That needs an administrator's tool with a kernel driver; this build uses only
  what Windows gives an ordinary user (see "Sensors").
- Changing the small Mini drawn inside the dashboard and the phone app's loader (`ui/`, `Munch.kt`). Only the phone's
  floating bot and its approval card change. The owner can ask for those later.
- macOS or Linux. The PC bot is Windows only today.
- New test suites. The owner tests by hand; existing suites stay green and existing checks of settings gain cases only
  where a checker gains a field (those live in the suites that already check `shared/config.mjs`).

## Anti-goals (a failure even if it works)

- **Mini lies about what Claude is doing.** A trick must never hide that Claude is working, listening, waiting for an
  answer, or using the PC.
- **A trick does something.** A saved move that could click, type, read the screen, open a file, run a command or call
  Claude is a failure, however it got there.
- **Hidden AI.** A reaction that sends anything to a model is a failure. Reactions are drawn from readings on the PC
  and nothing else.
- **The indicator moves.** The red microphone / screen / "Claude is using your PC" bar stays where it is. It never
  walks, hides or dresses up.
- **Mini is in the way.** Covering the place the person is typing, wandering over a full-screen game or a
  presentation, or making the fans spin for an idle animation.
- **Made-up numbers.** A reading the PC cannot give is shown as not available, never estimated.

## Approaches

1. **Extend the bot that exists (chosen).** The PC bot is C# drawn by its own painter and already knows where windows
   are (`Native.EnumWindows`, `GetWindowRect`, `DwmGetWindowAttribute`), already glides (`App.WalkTo`), and already
   holds the reviewed microphone, screen and permission behaviour. Add to it. The phone app learns to draw the same
   crab from the same design data, and gets that data over the device link it already has. Cost: the crab's drawing
   exists twice (C# and Kotlin), kept honest by one shared description of the crab and its poses.
2. **Rebuild Mini as a web page shared by the PC and the phone.** One drawing code. But it rewrites the bot, including
   the parts that were reviewed for the owner's capture and permission rules, a transparent always-on-top web view
   costs far more memory than the present bot, and a web view inside the phone's overlay service is heavy.
3. **A Claude desktop app** (an artifact installed from the Claude desktop app). It lives on claude.ai, against "let's
   make it as a local so that nothing else will be leaked", and it cannot run on the phone.

The owner left the how to the builder; 1 is the builder's call, stated to the owner.

## Constraints (the owner's standing rules, unchanged)

- The owner commits and pushes. Builders never commit, push, stash, reset, or touch git's index or refs, in either
  repository.
- Nothing personal in tracked files (names, addresses, serials, network names, account names).
- No silent microphone or screen capture, no hidden background AI, no insecure local endpoint. Stopping the bot stops
  capture. Hiding the character never hides a capture indicator.
- Everything stays local. No new network call leaves the PC or the phone for this work.
- No test data and no seed data. No new test suites.
- The phone: never type into it with `adb input`; installs are `adb install -r` without `-g`; never click a consent
  surface or write a grant by script.
- Existing rules for builders: `F:\mini-hub\.superpowers\build-rules.md`.

## 1. The character

**Clawd is the character**: the orange crab-like mascot of Claude Code, **exactly as the PC bot draws it today**
(`runtime/overlay/Clawd.cs`: the 24 × 15 grid, the same body, arms, four legs and eyes, the same orange,
rgb(215,119,87)). The owner said so twice: "I want exactly the same... that is the one we are using right now in
Claude mini bot". It is not redrawn, restyled, recoloured or given new proportions anywhere in this work, on the PC or
on the phone. Customizing means putting add-ons **on** it; an add-on never changes a cell of the crab itself.

The wardrobe and the Customize window offer no other built-in character and no body colour. The settings format keeps accepting what old settings hold (`avatar` of `blob`, `robot`, `cat`, `ghost`,
`bunny`; `skin`; `accent`), so a bot the owner already has keeps looking as it does; those choices are just no longer
offered. A bot drawn from a description (`avatar: custom`, its own `sprite`) stays exactly as it is today.

**Add-ons** are small pieces of pixel art worn on Clawd, one per slot:

| Slot | Built in (the first set) |
|---|---|
| head | cap, beanie, wizard hat, crown, headphones |
| eyes | glasses, sunglasses |
| neck | scarf, bow tie |
| feet | boots, sneakers |
| hand | coffee mug, small flag |

- An add-on is data: `{ id, name, slot, palette, art, at }`. `palette` has 8 colours at most. `art` is one picture
  (rows of palette keys, `.` for nothing), 28 cells wide and 21 high at most. `at` is where its top-left cell goes, as
  `[column, row]` on Clawd's own grid (24 wide, 15 high), and may be negative: there are **6 rows of headroom above**
  Clawd and 2 cells either side, for hats and things held.
- It is drawn after the body and follows the part it is worn on:
  - **head, eyes, neck:** `at` is measured from the body. A hop lifts them and a squash lowers them. Eyes glancing
    left or right do not move glasses.
  - **hand:** `at` is measured from the top-left of Clawd's **right** arm (the one that goes up in "one-up"), so the
    item goes up and down with it.
  - **feet:** `at` is measured from the top-left of a leg, and the picture is drawn once on **each of the four legs
    that is down** in the pose.
- **One home for the art.** The built-in add-ons are a catalogue of data in the plugin's `shared/` folder, beside the
  settings code; nothing built in is drawn by hand in C# or Kotlin. The runtime hands the catalogue to the PC bot, and
  puts the full art of whatever is worn into the look it reports (see "The phone"), so the hub and the phone never
  need a catalogue of their own.
- The bot's window grows to fit the headroom; where Clawd stands on screen does not change when a hat goes on.
- Add-ons are for Clawd. A bot with its own sprite has none (the person asks for the hat in that bot's description).
- **A new add-on from words** ("a red pirate hat"): Claude draws only that piece, the preview shows Clawd wearing it
  in every state, and "Use it" saves it into the wardrobe. At most 24 custom add-ons.
- The crab's eye colour and body colour are not add-ons and are not offered.

## 2. Moves: what Mini does, and when

Three words, used the same way everywhere (code, menu, skill):

- **A clip** is a short animation played on the spot. For Clawd it is a list of steps, each a pose from the parts
  Clawd already has (eyes: open, left, right, closed, wink; arms: down, up, one-up; feet: both, left, right) plus a
  lift (0–3 cells), a lean (−2..2 cells) and a time in milliseconds (60–2000). 40 steps at most. For a bot with its
  own sprite, a clip is up to 12 pictures in that bot's grid with a time each.
- **A habit** says when Mini does something: one **trigger** and a list of **steps**. 12 steps at most.
- **A move** is what a person makes and keeps: a name, an optional clip, and one habit that uses it.

**Steps** (the whole list; nothing else is a step):

| Step | What it does |
|---|---|
| `play <clip>` `[times]` | Plays a clip where Mini stands |
| `walk <place>` | Walks to a place (see below), feet moving |
| `sit`, `hang`, `peek`, `nap`, `wave`, `look-at-cursor` | Built-in poses held for a time |
| `say "<text>"` | A small bubble of plain text beside Mini, 60 characters at most, gone after a few seconds |
| `wait <ms>` | Holds |
| `home` | Walks back to where the person keeps Mini |

**Places:** `taskbar`, `window-top` (the top edge of a window, see "Where Mini may stand"), `screen-edge`, `cursor`
(near it, never under it), `home`.

**Triggers:**

| Kind | Triggers | Notes |
|---|---|---|
| Rest | `idle` | Chosen at random among the idle habits, as often as the "How often" setting says |
| What Claude is doing | `thinking`, `working`, `done` | The habit's clip replaces the standard pose for that state, on the spot. No walking. |
| The PC | `battery-low` (≤ 20%, and again ≤ 10%), `charger-in`, `charger-out`, `cpu-busy` (≥ 90% for 30 s), `memory-high` (≥ 90%), `hot` (system temperature ≥ 85 °C, or the graphics card ≥ 85 °C), `disk-low` (the system drive ≤ 10% free), `network-lost`, `network-back`, `welcome-back` (the PC is unlocked), `late-night` (once, after 1:00 at night), `window-gone` (the window Mini stood on closed or was minimized) | Each fires once when it becomes true, not again until it has been false; at most one reaction a minute |

**Built in, so it works before anyone prompts anything:** a handful of idle habits (walk the taskbar, sit on a window
with legs over the edge, hang from a title bar, peek from behind a window's edge, nap, follow the cursor with its
eyes) and one reaction for each PC trigger (for example `battery-low`: droop, then `say "Battery at 20%"`; `hot`:
fan itself; `window-gone`: fall to the taskbar, shake it off). Built-in `say` texts may hold one number from the
reading that fired them.

**The order of things (who wins):**

1. Listening, a question waiting for the owner, an error, and computer control: Mini is at home in the standard pose
   for that state. No move can replace these, and none can be prompted for them. The one walk that exists today stays
   exactly as it is: while Claude shows the person a point on the screen, Mini walks beside that point and back
   (`App.ShowPoint`).
2. Thinking, working, done: Mini is at home; the standard pose, or the person's clip for that state. The words under
   Mini and on the panel still say what Claude is really doing.
3. A PC reaction.
4. An idle habit.

When something higher starts, whatever was playing stops and Mini goes home at once (no slow walk).

**A habit for thinking, working or done has exactly one step: `play`.** The clip loops while the state lasts (for
`done` it plays once). No `say`, `wait`, walk or pose step is accepted there. A `play` step names the move's own clip
or a built-in one.

**A reaction that cannot play yet is kept, not lost.** If a PC trigger fires while something higher is going on, the
latest one of each trigger is held and plays when Mini is next free, if it is still true and no more than 10 minutes
old; otherwise it is dropped.

**Bots that are not Clawd** (a bot with its own sprite, or one of the old characters): walks, places, `say`, `wait`
and `home` work, using the bot's resting and working pictures. `sit`, `nap` and `wave` show the resting picture (the
blink picture for `nap`) at the place; `hang` and `peek` are skipped. The built-in idle habits and reactions are
written so that they still make sense that way. Nobody designs new poses for those bots in this work.

**Where Mini may stand.** The bot reads the rectangles and stacking order of visible top-level windows and the taskbar,
and nothing else about them (no titles, no contents, no screenshots). A window's top edge is a place only where that
strip is on screen and not covered by another window; a maximized window has none, so the taskbar is used. Mini stays
off the caption buttons' corner, never stands on its own windows, the prompt panel, or a window that is being asked
about, and when its window is dragged it rides along; when the window goes, `window-gone` fires.

**When moves do not run at all:** reduced motion is on; the "Play around" switch is off; a full-screen window is in
front (a game, a video, a presentation); the session is locked; the person is dragging Mini; the prompt panel is open
(idle habits only pause; reactions may still play at home). On battery below 20% idle habits stop.

**Cost.** Window rectangles are read only while a move needs them, a few times a second. An idle bot costs what it
costs today.

**Settings.** Kept with each bot (in its profile): its `addons`, what it is `wearing`, its `moves` (each with its own
on/off), and `play`: Play around (on/off, on by default) and How often (rarely / sometimes / often; sometimes by
default). Kept once for everything (beside the profiles): `status`: Show PC status (the strip, off by default) and
React to my PC (on/off, on by default). The settings version goes from 4 to 5, and the guard that stops an older
session's copy from wiping newer fields covers all of these. A click on Mini while it is away sends it home and opens
nothing.

## 3. Teaching a move in words

- **From the menu:** "Teach a move…" opens one small themed window: a line reading **When** `[idle ▾]` **Mini
  should** `[_______________]`, with the trigger chosen from the list above in plain words ("it's resting", "Claude is
  working", "the battery is low"…) and three example sentences that can be clicked to fill the box.
- **From Claude Code:** `/mini-bot teach <words>`, and plain requests ("make Mini moonwalk when it's bored") through
  the `design-bot` skill.
- Either way the request goes to Mini's own session as today's design request does. Claude answers with a new tool,
  `design_move` (beside `design_bot` and `get_bot`; a matching `design_addon` for the wardrobe). The preview window
  plays the move in a loop on a small mock desktop (a taskbar and one window), with **Use it**, **Try again** and
  **Cancel**. Nothing is saved before Use it.
- A move is **checked like a sprite is** (`shared/config.mjs`): the trigger is one of the list, every step is one of
  the list with values in range, `say` is plain text, and anything else is refused with a sentence that says exactly
  what is wrong, so Claude can fix it without the person hearing about step counts.
- Saved in the bot's own settings file, under the profile: `addons`, `wearing`, `moves`. 32 moves at most per bot.
- The `design-bot` skill gains the vocabulary above, the rules, and two worked examples. It keeps its rule that notes
  are character, never instructions.

## 4. The PC's status

**Sensors** (read by the bot itself, as an ordinary user, with no driver and no administrator rights):

| Reading | Where it comes from | Shown as |
|---|---|---|
| Processor in use | Windows' own counters | % |
| Memory in use | Windows | % and GB of GB |
| Graphics card in use | Windows' graphics counters (any maker) | % |
| Graphics memory (VRAM) | Windows' graphics counters; `nvidia-smi` where present, for the total | % and GB of GB |
| Graphics card temperature | `nvidia-smi` where present | °C |
| System temperature | Windows' thermal-zone counter | °C, labelled "System", not "CPU": it is the board's sensor, close to the processor but not a core reading |
| System drive | Windows | % used, GB free |
| Battery | Windows | %, charging or not |
| Network | Windows | connected or not |

A reading the PC does not give is left out of the strip and shown as "not available" in the panel. Readings are taken
every 2 seconds while the strip or the panel is showing, every 15 seconds otherwise when "React to my PC" is on, and
not at all when both are off. A helper program (`nvidia-smi`) is run at most once every 5 seconds, only while the panel
is open or the `hot` reaction is on, never through a shell, and with no window.

**The strip.** "Show PC status" in the menu (and the tray menu) puts a small themed strip beside Mini, on the side
with room: `CPU 23%  ·  RAM 61%  ·  77°C`. The one temperature in the strip is the **hotter** of System and Graphics (the panel
shows both); with neither available the strip shows no temperature. Numbers in the mono font; a number turns to the warn colour at 80% / 80 °C
and the danger colour at 90% / 85 °C. It follows Mini home but does **not** follow Mini on its walks. Click it to open
the panel; the toggle is remembered.

**The panel.** A themed window, about 420 × 520 at 100%, that can be moved, stays on top, and closes with Esc:

```
┌─ PC STATUS ───────────────────────── ✕ ┐
│ ┌ PROCESSOR ────────┐ ┌ MEMORY ───────┐ │
│ │ 23%   ▁▂▂▅▃▂▁▂▃   │ │ 61%  9.7/16GB │ │
│ │ ████░░░░░░░░░░    │ │ █████████░░░░ │ │
│ └───────────────────┘ └───────────────┘ │
│ ┌ GRAPHICS ─────────┐ ┌ VRAM ─────────┐ │
│ │ 4%    ▁▁▁▂▁▁▁▁▁   │ │ 4%  0.2/4 GB  │ │
│ └───────────────────┘ └───────────────┘ │
│ ┌ TEMPERATURE ──────────────────────┐   │
│ │ System 77°C      Graphics 60°C    │   │
│ └───────────────────────────────────┘   │
│ ┌ DRIVE ──┐ ┌ BATTERY ──┐ ┌ NETWORK ──┐ │
│ │ 71% used│ │ 84% ⚡     │ │ Connected │ │
│ └─────────┘ └───────────┘ └───────────┘ │
│ Up 3 h 12 min           Updated just now│
└─────────────────────────────────────────┘
```

Outlined cards with the hard offset shadow, the card title bars, a stepped (pixel) line for the last 60 seconds of
each of the first four. Nothing in it is a button except close. A small Mini in the title bar wears the reaction
of the moment (fanning when hot). The history lives in memory only and is gone when the panel closes.

## 5. The menu and the Customize window, in the Claude look

**The look on the PC bot.** The colours, outline (2 px), hard shadow (4 px card, 3 px button) and type roles come from
`F:\mini-hub\design\tokens.json`; the values are **copied** into the plugin (`runtime/overlay/Theme.cs`) with a
comment saying where they come from, because the plugin cannot depend on the hub's repository. Dark is the default;
the existing "Panel theme" choice (dark / light) picks the dark or light column. Fonts: Archivo and JetBrains Mono if
the PC has them, else the fonts the bot uses today (no font files are added to the plugin in this work).

**The right-click menu** stops being a recoloured Windows menu and becomes the bot's own themed popup:

```
┌──────────────────────────────┐
│ [crab]  Mini                 │
│         resting              │
├──────────────────────────────┤
│ [Prompt] [Summarize] [Shot]  │   quick actions, with their shortcut keys
│ [Claude Code]                │
├──────────────────────────────┤
│ Dress up…                    │
│ Teach a move…                │
│ Play around            [on ] │
│ Show PC status         [off] │
├──────────────────────────────┤
│ Change bot                 ▸ │
│ Assistant                  ▸ │
│ Permissions                ▸ │   each with its state as a small chip
│ Settings…                    │
├──────────────────────────────┤
│ Hide            Turn Mini off│
└──────────────────────────────┘
```

Every item the present menu has is still there and does what it does now ("Stop computer control" appears at the top,
in the danger colour, whenever control is on). It works by mouse and by keyboard (arrows, Enter, Esc, the menu key),
keeps its accessible names, closes when it loses focus, and the tray icon opens the same popup.

**Customize** becomes a themed window with four tabs:

1. **Dress up** — a large live Clawd, the five slots as rows of tiles (the built-in items, the person's own, "none"),
   and "Describe a new one…". Changes show at once on the preview and on the real bot, as today.
2. **Moves** — the list of moves grouped by when they happen (Resting, While Claude works, My PC), each with a switch,
   a play button that previews it, and delete for the person's own; "Teach a move…"; Play around; How often; React to
   my PC.
3. **Bot** — name, size, opacity, position, how it talks (what exists today), and "Design a whole new bot…".
4. **Panel** — panel theme, long replies, reset the chat panel, shortcuts (what exists today).

Avatar, Skin and Accent rows are gone from it. A bot that has an old character or a custom sprite shows that bot in the
preview with the line "This bot has its own look. Add-ons are for the crab." and a button "Switch to the crab".

The preview window used by `design_bot` gets the same look. The prompt panel takes the new colours through the
palette; its layout is not changed in this work.

## 6. The phone

- **The floating bot is Clawd**, drawn from the same grid and the same parts as on the PC, with **no disc behind it**:
  the crab stands on its own small shadow, as on the PC. Its size on screen stays about what the bubble is now (64 dp
  wide), grown for headroom when a hat is on.
- **Poses by state, the PC's:** resting (blink and glance), thinking (eyes look around), working (feet alternate, an
  arm goes up and down), needs you (arms up, plus the orange outline tag "needs you"), asleep (eyes closed, dimmed),
  listening (arms up, and a **red outlined tag "listening"** under the crab in place of the red ring; the Talk sheet
  remains the only place the microphone opens and is on screen the whole time).
- **It wears what the PC's bot wears**, and if the PC's active bot is one with its own sprite, the phone draws that
  sprite with its state pictures. Clips for thinking / working / done are **not** played on the phone; habits, walks,
  bubbles and PC reactions are not either. The phone's "remove animations" setting still stops all motion.
- **States on the phone stay the six it has** (resting, listening, thinking, working, needs you, asleep). The PC's
  "done" hop and "error" face are not added to the phone in this work.
- **Sharp pixels.** A cell is a whole number of the screen's own pixels (the largest that fits the width), and the
  crab is centred in what is left; cells are never blurred or stretched.
- **How the look gets there.** The PC bot's runtime reports one ready-made **look** with its state:
  `{ avatar, skin, sprite?, worn: [the full art of each add-on being worn] }`. The hub already reads the bot's state
  (`core/src/connectors/mini.ts`); it passes the look to the phone as one new, optional message on the existing device
  link, on each connection and whenever the look's content differs from what it last sent (not on every poll). The
  phone checks it with the same limits as the PC, stores it in the app's private storage, and draws from it; an
  invalid look is ignored and the last good one kept. With no hub or before the first sync, the phone draws plain
  Clawd. Whether motion is reduced is the phone's own setting and is not part of the message. The phone app already
  ignores a message type it does not know, and an older hub simply never sends one, so old and new work together.
- The phone needs a drawer for a bot with its own sprite (it has none today), with that bot's pictures for resting,
  blink, listening, thinking and working; "needs you" and "asleep" use the resting picture with the tag, dimmed for
  asleep.
- The approval card's small bot (`ApprovalCard.kt`) uses the same drawing.
- Nothing else in the phone app changes.

## What changes where

| Place | Change |
|---|---|
| `shared/config.mjs` (plugin) | `addons`, `wearing`, `moves` in a profile; `play` (on, how often), `status` (strip on/off, react on/off); their checkers and limits; settings version up by one, old settings read as before |
| `runtime/overlay/` (plugin) | add-on layers in `Clawd.cs`; a move player and chooser; window places; sensors; the strip; the status panel; the themed popup menu; the new Customize window; the look's values in `Theme.cs`; the preview window for moves and add-ons |
| `hooks/` and `skills/design-bot` (plugin) | tools `design_move`, `design_addon`; `/mini-bot teach`; the skill's new sections |
| `README.md`, plugin version | described; the version goes up (0.10.0 is spoken for by Phase 5's plan, so the builder picks the number and notes it in both plans) |
| `core/`, `protocol/` (hub) | the profile's new fields; the look message on the device link; example files for it |
| `android/` (phone) | the Clawd drawer with add-ons and sprite bots; the look store; the overlay without the disc; the app version up |

## Checking before hand-over (the builder's own walk-through; the owner tests after)

- Every item of the old menu, reached from the new one by mouse and by keyboard.
- Each built-in add-on on each pose; two add-ons that overlap (headphones and glasses); the largest hat at the smallest
  bot size at 100% and 150% scaling.
- Each trigger fired for real where that is possible without harm (unplug the charger, switch Wi-Fi off and on, lock
  and unlock), and by a builder-only switch for the rest; none of them twice in a minute.
- A move refused by the checker for each kind of wrong value, with a sentence that says what to fix.
- Moves stop and Mini is home the moment a prompt is sent, a question appears, and the microphone opens; the red bar
  is where it always is.
- A full-screen video in front: Mini stays put.
- The strip and the panel on this PC show memory, processor, graphics, VRAM, both temperatures, drive, battery,
  network; on a reading that is missing, "not available".
- The phone: the crab in each state in the trial build; the look arriving from a practice hub on made-up data; an
  invalid look ignored.
- Existing suites green in both repositories; a search for personal data and secrets over both.

## Left to the builder

- The exact pixels of each built-in add-on and of the built-in poses (`sit`, `hang`, `peek`, `nap`, `wave`), within
  the grid and headroom given. They must read at the small size.
- How the walk looks (speed, steps per second, how Mini turns round), and the fall for `window-gone`.
- The move player's internals, how often windows are read, and how "covered" is worked out.
- Names of new files, classes and settings keys beyond those given; the layout of the Bot and Panel tabs.
- The name and shape of the look message on the device link, and how an older peer ignores it.
- The built-in habits' exact steps and `say` texts (short, plain, friendly, no exclamation marks in a row).
- How many frames the status history keeps and how the stepped line is drawn.
- How tasks are split and ordered. A sensible order: the look and the menu; the wardrobe; the move player with
  built-in habits; teaching moves; sensors, reactions, strip and panel; the hub and the phone.
