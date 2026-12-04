# Mini alive: report for the owner

Date: 2026-12-04. Nothing is committed. Nothing is installed. Nothing was seen on a real phone, and the teach tools
were never run inside a real Claude Code session (a real session against a practice bot would push your real
settings into it). Everything below was checked by the test suites, by reading, and on a practice copy of the bot
that never touched your real bot, hub or windows.

What was checked by the machine (all pass now):

- Mini Bot 0.9.1: plugin validate, 124 plugin tests, 100 runtime tests, type check, the overlay compiles.
- Hub: `npm run check`; vitest 22 files, 197 of 197.
- Phone: 63 Android unit tests and the release build (app 0.5.1).
- A search for secrets and personal data over both repositories: nothing real found.

No new test files were added. Cases were added to existing test files where the approved plan said so.

A last walk-through on the practice bot covered the menu, all 13 add-ons, the poses, idle moves on the taskbar and on
a window, a window closing under Mini, who wins, all 12 reactions, the strip and panel (figures matched independent
reads), teaching with 12 kinds of wrong value refused, the Teach window and shutting down: 45 checks right, 1 wrong
(the card queue, section 4), 9 that only you can do (section 6).

Files you need:

- Mini Bot 0.9.1: `F:\claude mini-bot` (push it; the phone downloads it from GitHub)
- Desktop installer: `F:\mini-hub\shell\src-tauri\target\release\bundle\nsis\Mini Hub_0.1.0_x64-setup.exe`
- Phone app 0.5.1: `F:\mini-hub\android\app\build\outputs\apk\release\app-release.apk`

## 1. Do these first, in this order

1. **Close every Claude Code session that was open before the update**, and after updating turn Mini off and on once
   (`/mini-bot stop`, `/mini-bot start`). Do this before dressing the crab or teaching a move. An old 0.9.0 bot that
   starts after the update reads the new settings with the old rules and drops the add-ons, clothes, moves and PC
   status at its first change. This cannot be fixed in the old code.
2. **Commit both repositories.** In `F:\mini-hub` the commit must include four example files that git does not track
   yet: `protocol/examples/link/pairing-words.json`, `protocol/examples/link/invalid/hello-no-token.json`,
   `protocol/examples/link/valid/look.json`, `protocol/examples/link/invalid/look-too-many-colours.json`. The first two
   were hidden by the ignore rules for pairing data and tokens since Phases 2b–4, so a fresh clone failed its tests. I
   added an exception for exactly those two files in `.gitignore`. They hold invented values only.
3. **Push the plugin**, then `claude plugin update mini-bot`, then stop and start Mini.
4. **Install Mini Hub** from the new installer over the old one (the version number stays 0.1.0).
5. **Install the phone app** 0.5.1 over 0.5.0: `adb install -r <the APK>` without `-g`, or open the file on the phone.

A bot you once dragged may sit a few pixels off its old spot after the update. Drag it back once.

## 2. What you can try now

### The crab and its add-ons

- The character is the orange Claude Code crab exactly as Mini drew it before. It is never redrawn.
- **Dress up…** in the right-click menu: 13 add-ons (cap, beanie, wizard hat, crown, headphones, glasses, sunglasses,
  scarf, bow tie, boots, sneakers, coffee mug, small flag), worn in five places (head, eyes, neck, hand, feet). A
  change shows on the bot at once.
- A held item moves with the arm. Boots show only on legs that are down.
- "Describe a new one…" asks Claude for a new add-on in your words.

### The menu and Customize

- Right-click Mini, or the tray icon: one themed menu in the hub's look. Left-click on the tray icon still shows or
  hides Mini.
- Customize has four tabs: Dress up, Moves, Bot, Panel. The window fits the screen at high scaling and scrolls when it
  must.

### Moves

- When idle, Mini walks the taskbar, sits on a window, hangs from a title bar, peeks from behind a window, naps, or
  watches the cursor. With every window maximized it sits and peeks on the taskbar.
- **Play around** switches all of it. **How often**: Rarely (every 6–10 minutes), Sometimes (2–4 minutes), Often
  (40–90 seconds).
- Mini goes home at once, with no walk, for a question card, listening, computer control, an error, or when Claude
  points at something. A click on Mini while it is away also brings it home, and opens nothing.
- Nothing plays with reduced motion on, Play around off, a full-screen window in front, a locked PC, while you drag
  it, or in the first minute. Idle moves pause while the panel is open or on low battery.
- A move can only move Mini's own window, change its pose and show a bubble. It cannot click, type, read, open or run
  anything.

### Reactions to the PC

- Twelve built-in reactions: battery low, charger in, charger out, processor busy, memory nearly full, hot, drive
  nearly full, network lost, network back, welcome back (after unlock), late at night, and the window Mini sat on
  closing.
- Mini only reacts. It fixes nothing and tells Claude nothing. No reading leaves the PC.
- At most one reaction a minute. One that had to wait plays only if it is still true and no more than 10 minutes old.
- **React to my PC** in the Moves tab switches them all; each one has its own switch too.

### PC status

- **Show PC status** puts a small strip beside Mini: processor, memory and the hotter of two temperatures.
- **PC status…** opens the panel: processor, memory, graphics, graphics memory, temperature (System and Graphics),
  drive, battery, network, with a line for the last minute on the first four. Esc closes it.
- "System" is the board's sensor, not a processor-core reading. "Graphics" comes from the NVIDIA helper program.
- A reading the PC does not give is left out of the strip and reads "not available" in the panel. No number is ever
  made up.

### Teaching in words

- `/mini-bot teach moonwalk along the taskbar when you're bored`, or **Teach a move…** in the menu, or ask Claude.
- Claude designs the move as checked data. A preview plays it in a loop beside the bot. Nothing is kept until you
  press **Use it** in the bot's panel. Try again, Cancel and a time-out change nothing.
- The same goes for a new add-on ("give Mini a red pirate hat").
- A move or add-on with a wrong value is refused with the exact fault, so Claude can fix it.

### The phone

- The floating crab is the same crab, with the same add-ons, and no disc behind it. It does not walk about.
- Put a cap on the PC's bot: the phone's crab wears it within a few seconds (through the hub).

## 3. Decisions I took where the design and the code disagreed

You can overrule any of them. Each is a small change.

| Decision | Why | To undo |
|---|---|---|
| The strip, the status panel and the speech bubble are left out of **every** screenshot and screen recording, yours too | The design says a reading never reaches Claude; a screen picture sent to Claude would carry it | One line each |
| With the panel closed, the NVIDIA helper runs at most once a minute and never on battery (the design allowed every 15 seconds all day). With the panel open: every 5 seconds, on battery too | Polling the graphics card can keep it awake on battery | One number and one check |
| A reading hovering at a threshold fires once, then not again until it is clearly back to normal (processor below 80%, memory below 85%, temperature below 80 °C, drive above 12% free) | Your drive sits at the "nearly full" line; it would have repeated all day | Four numbers |
| Use it, Try again and Cancel are in the bot's panel card, not on the preview window | That is how the bot design preview already works; only the bot's own panel can accept | A later change |
| Dress up and the Moves switches apply at once; the Bot and Panel tabs keep Save and Cancel | The design said "at once"; the old window had Save for everything | One button |
| An old character (blob, robot, cat, ghost, bunny) shows on the phone as a crab in that bot's colour | The phone has drawers for the crab and for pixel-art bots only | A drawer later |
| `/mini-bot set skin`, `accent` and `avatar` still work | The settings format still holds them; only the windows stopped offering them | Remove three fields |
| Computer control no longer describes Mini's own windows to Claude | A reading in a screen-reader label could have reached Claude or the log. Steps aimed at the bot are still refused; nothing else about permissions changed (confirmed by the reviewer) | Two small edits |
| Graphics memory used and total both come from the NVIDIA helper's line | The first build mixed two cards' numbers | — |
| A "PC status…" menu row was added | The panel could only be opened with the mouse | Remove the row |
| The size limit for settings sent to the bot went from 1 MiB to 8 MiB | Big pixel-art bots with taught moves did not fit; the sender would have retried for ever | One number |

## 4. Things to know

- **After you show Mini again or switch Play around back on, a reaction that is still true plays once more**, about a
  minute later. The same happens after a restart and after switching React to my PC off and on.
- **Riding along is jerky.** If you drag the window Mini stands on, Mini follows in quarter-second steps. If that
  window's text cursor is near its top edge, Mini drops to the taskbar instead (it never covers the text cursor).
- **The phone's crab is a step smaller while it holds the mug or the flag** (up to a quarter at some screen sizes). On
  the PC it keeps its size. Say if you want the phone changed.
- **A pixel-art bot with one picture for thinking or working** sways on the PC and stands still on the phone.
- **Redesigning a pixel-art bot to a new size or palette drops its taught picture moves**, without telling you.
- **A taught "sit", "hang" or "peek" needs a walk to a place first**, or it is skipped. The skill now tells Claude so.
- **Customize on a narrow screen at high scaling** (for example 1280 wide at 150%): the Save and Close buttons can go
  off the right edge. Your screen is not affected.
- **Customize and the Teach window can be dragged over the top strip** where the access badge and the listening mark
  show. They open below it; the status panel cannot be dragged there at all.
- **The Customize preview stage** shows a real reading for about 4 seconds when you press Play on a reaction row.
  That window is hidden from the bot's own pictures, but a computer-control look in those seconds could see it.
- **A second preview card can vanish after seconds.** If Claude sends a new add-on while a move's preview card is
  still up, the second card waits behind the first, but its five minutes start when it was sent, not when you see it.
  This is the old card queue (`runtime/lib/cards.mjs:36-37`), not changed by this job. Answer one preview before
  asking for the next, or ask Claude to send it again.
- One older test (`runtime/test/assistant.test.mjs`, a 30 ms card time-out) can fail when three suites run at once. It
  passes alone.

The full list of small open points, with file and line, is in
`F:\mini-hub\.superpowers\sdd\2026-12-03-mini-alive\progress.md` and `final-review.md` beside it.

## 5. An older weakness, outside this job

Computer control refuses to type into a password field. That refusal is skipped when Windows is too slow to describe
the field (more than 1.5 seconds): `runtime/lib/computer.mjs:470`, `runtime/overlay/Computer.cs:436-437`. This is from
before this job and I did not change it. It should refuse when it cannot tell. Say if you want it fixed.

## 6. Checks only you can do

On the PC:

- Right-click Mini: move through the menu with the arrow keys, open each submenu, Esc. Right-click the tray icon: the
  same menu.
- Dress up…: a cap and glasses; then ask Claude "give Mini a red pirate hat" and press Use it.
- `/mini-bot teach moonwalk along the taskbar when you're bored`: watch the preview, press Use it.
- Leave the PC for a few minutes with a window open that is not maximized: Mini sits on it, hangs from it or peeks.
  Drag that window: Mini rides along. Close it: Mini falls to the taskbar and walks home.
- Show PC status and PC status…: compare with Task Manager's Performance view.
- Pull the charger and put it back; switch Wi-Fi off and on; lock and unlock: one reaction each, at most one a minute.
  On battery, let it fall under 20%.
- Send a prompt while Mini is walking, answer a question card, open the microphone: Mini is home at once and the red
  bar stays where it always is. Play a full-screen video: Mini stays put.
- Type something in the panel, attach a snip, then send from Teach a move…: only the teach request goes; the snip and
  your typed text stay.
- If you use more than one screen, a screen at 150% or more, or a screen reader: the menu, Customize, the strip and
  the panel on each.

On the phone (hub running, phone linked):

- The crab with no disc, in each state: resting, thinking, working, needs you, asleep, listening with the red
  "listening" tag.
- Put the cap on the PC's bot: the phone's crab wears it within a few seconds.
- "Remove animations" in the phone's settings: the crab stops moving.

## 7. The later phases

Phases 5, 6 and 7 are not started. Their plans' version numbers were moved up to make room for this job (phone app
`versionCode` 7 and 8; the runtime's version 10 and 11). Nothing else in those plans changed.
