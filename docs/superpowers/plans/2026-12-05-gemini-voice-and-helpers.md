# Gemini voice and six helpers: Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Mini talks with the owner in real time through Gemini (a microphone toggle), answers typed small talk through Gemini when the owner allows it, hands every real request to its own Claude Code session, lets only the owner's recognised voice do things, and gains six helpers: undo, honest results, a to-do list, calendar with meeting heads-up, a morning briefing and focus mode.

**Architecture:** The runtime (Node) keeps the Gemini key (Windows-encrypted), talks to Gemini's text API, runs one small router that decides Gemini or Claude, and hands the overlay a short-lived token for voice. The overlay (C#) owns the microphone, streams it to Gemini Live while the toggle is on, plays Gemini's voice, and scores each stretch of speech against the owner's voiceprint on this PC. Claude Code stays the only thing that acts: Gemini's one real tool, `ask_claude`, queues the owner's own words for Mini's own session. The six helpers are runtime stores with routes, a few Claude tools, and overlay surfaces.

```
 typed ──> POST /v1/prompts ──> router ─┬─ Gemini (text) ─ ask_claude ─┐
                                        └──────────────────────────────┼─> prompt queue (only: 'main') ─> Mini's Claude session
 mic ON ─> overlay ─ audio ─> Gemini Live (token from runtime) ─ tool call ─> POST /v1/live/turn (overlay key + who spoke) ─┘
                              └─ each stretch of speech scored on this PC against the voiceprint (owner / other / unsure)
 Claude's answer ──> the bot's bubble + local Windows voice (never sent to Google)
```

**Tech Stack:** As today. Plugin: plain ES modules in `shared/` and `runtime/lib/`, Node 24, the mod's TypeScript hooks, C# 5 WinForms compiled by Windows PowerShell 5.1 `Add-Type`. Gemini: its public HTTP API (`fetch`) and Live WebSocket (`System.Net.WebSockets.ClientWebSocket`). Voice ID: sherpa-onnx with a small speaker-embedding model, installed once. No new package in the plugin.

**Spec:** `docs/superpowers/specs/2026-12-05-gemini-voice-and-helpers-design.md` (binding; its "Design" section 1–6 are cited below as S1–S6). Also `.superpowers/build-rules.md` and `AGENTS.md` in `F:\mini-hub`.

## Calls this plan makes (the owner may overrule any before its task starts)

1. **`Prompts` learns `only: 'main'`.** A queued prompt can be for Mini's own session only, and is handed to no other session, whatever the target is. (S2 "Which Claude session"; Task 10.)
2. **Runtime `VERSION` becomes 10, and the later plans move up by one** (Phase 5 → 11, Phase 6 → 12). This job comes first, so it takes the next number. Plugin **0.9.2**. (Task 14.)
3. **Anything that says who spoke is overlay-only** (`fromOverlay`): the live-turn route, the voiceprint routes, the key and calendar link. Nothing that can read `runtime.json` can claim to be the owner.
4. **Voice ID starts with a spike (Task 11).** If neither sherpa-onnx route works under `Add-Type`, the task stops and reports; the owner decides.
5. **The settings gain a `voice` group** and `hotkey.talkLive`; the settings `version` rises by one, older files read as newer with the defaults, and older sessions cannot wipe the new group (`keepWhatACopyCannotHold`).
6. **Builders never touch git.** The controller makes one local commit per finished task (named files, never `add .`) and never pushes. This replaces "the owner commits" in `build-rules.md` for this job only (the owner allowed it on 2026-12-05), and Task 1 amends that file.
7. **The owner's earlier rule "One brain... no API key path" is changed for chat and voice only.** Task 1 amends `build-rules.md` and `docs/03`/`docs/09` to say Gemini may do talking and nothing else.

## Global Constraints

Every task's requirements include this section. Values are copied from the spec.

- **Plugin 0.9.2; runtime `VERSION` 10; the hub stays 0.1.0; no phone change.** The new routes are PC-only: add them to the runtime's PC-only lists (`PC_ONLY_PREFIXES` / `PC_ONLY_ROUTES`), and register the new Claude tools only on the PC and in Mini's own session.
- **No image generation anywhere.** Nothing needing a billing account: free-tier Gemini only.
- **Owner's rules:** "do not silently activate microphone capture"; "Stop active screen and microphone access when the companion stops"; "Never let hiding the character conceal active screen or microphone capture indicators"; "Do not fake working voice input"; "do not expose insecure local endpoints"; "everything should come under the permission that I give"; deleting, adding or sending still asks. No new test suites, no test or seed data, no Playwright; update an existing test only where this work changes what it pins.
- **Gemini does talking only.** It never touches files, apps, the screen, browsing or messages. Its tools are exactly: `ask_claude`, `todo_add`, `todo_list`, `todo_done`, `calendar_today`, `focus_start`, `focus_stop`, `remind_me`, `undo_last`. `ask_claude` takes **no text** from Gemini: the runtime sends the owner's own words (the typed text, or the Live transcript of the person's last turn).
- **What reaches Google:** typed messages only while Quick chat is on (off by default, consent first), minus any message that starts with "Claude,"; speech only while Talk live is on. Never: Claude's answers, to-do text, event titles/attendees/descriptions, the calendar link, the key, the voiceprint, files, screenshots, attachments, slash commands.
- **Secrets** (Gemini key, calendar link, voiceprint) live only as Windows-encrypted (per-user) files under `%APPDATA%\ClaudeMiniBot`. Never in settings (they are synced into sessions), `/v1/state`, logs, notices, error text, tool answers, git or Claude's context.
- **Limits:** to-dos 200 items, 300 characters each; undo keeps the last 10; enrolment is 5 sentences; adaptive voiceprint at most 30 samples, one added per minute, the 5 enrolment samples never rolled out; Talk live switches itself off after **10 minutes** of nobody speaking; calendar fetched every **15 minutes**; heads-up default **10** minutes (0 = off, up to 60); the briefing runs only within **90 minutes** after its time; typed messages stay with Claude while it works and for **5 minutes** after its last reply; the live (spoken) path hands off the same way.
- **Words:** plain, short, sentence case, no "successfully". Exact strings are given where they matter.
- **C# 5 only** (no `$"..."`, `?.`, `=>` members, `nameof`, `out var`, tuples, auto-property initialisers; `GetTickCount64` by P/Invoke). Only the assemblies `overlay.ps1` already references (add one to its list only if a task says so).
- **`shared/config.mjs` keeps no imports.** The indicator code (`BuildBadge`, `ApplyBadge`, `ControlFrame`, the listening pill) is not moved or hidden by any task.
- **Nothing personal** in code, docs or examples. Paths under the user's folder are written `$HOME/...`.
- **The look:** new windows use `Theme.cs` / `ThemedPopup.cs` / `CardPanel` like the existing Customize window; no new colours.
- **Checks** (run what the task touched; all in Task 14). Plugin, from Git Bash:
  ```
  cd "/f/claude mini-bot"
  claude plugin validate .
  claude plugin test .
  MINI_BOT_HOME="$(mktemp -d)" node --test runtime/test/*.test.mjs
  node F:/mini-hub/node_modules/typescript/bin/tsc -p .
  powershell.exe -NoProfile -ExecutionPolicy Bypass -File runtime/overlay.ps1 -CompileTo "$(cygpath -w "$(mktemp -d)")\\overlay-check.dll"
  ```
  The last prints `compiled` or the compiler's errors. Never `npx tsc`.

### Testing safely (every manual run in this plan)

- **A practice bot, never the owner's.** `S="$(mktemp -d)"; export MINI_BOT_HOME="$S/bot" LOCALAPPDATA="$S/local" APPDATA="$S/roaming" MINI_BOT_PRACTICE=1; mkdir -p "$MINI_BOT_HOME" "$LOCALAPPDATA" "$APPDATA"`. Start `node runtime/server.mjs --serve` in the background; token and port are in `$MINI_BOT_HOME/runtime.json`; call routes with `curl -s -H "authorization: Bearer $TOKEN"` and `MSYS_NO_PATHCONV=1`. Stop with `POST /v1/shutdown`, then delete `$S`. Write practice settings with the Write tool, as in `docs/superpowers/plans/2026-12-03-mini-alive.md` > Testing safely (every shortcut `off`, `assistant.session` false).
- **There is no Gemini key and no calendar link in any run.** To exercise Gemini code, write a throwaway local fake server in the session's scratch folder (never in the repository, never committed) and point the code's base URL at it through an environment variable the task names. Real Gemini is the owner's test.
- **Never:** click a consent card or script one; use the owner's key, calendar, voiceprint or bot; run a real Claude Code session against the practice runtime; open a real microphone in a run (the overlay's capture is the owner's test); install anything on the phone.

## Review Focus

Each line is pinned to its task by a **Review step** (no new test files; the reviewer walks the code and a practice run).

1. **RF1 A stranger's voice reaches Claude.** Through any path (a Live tool call, the old "hey Mini" listener, a replayed route call), `ask_claude` and every local tool are refused by the runtime when the speaker is not the owner or is unsure, and chat still works. Typed text counts as the owner. (Tasks 10, 12)
2. **RF2 Audio goes to Google when it should not.** Nothing is sent while the toggle is off, after the companion stops, after the PC locks, after a `gemini` trust drop, or while Windows reads Claude's answer aloud (unless "I use headphones" is on); the red indicator and the live ring are on the whole time audio flows, hidden or not. (Task 12)
3. **RF3 A secret leaks.** The key, the calendar link and the voiceprint appear in no `/v1/state`, log line, notice, error message, tool answer, `/mini-bot status`, settings file or Claude prompt. (Tasks 1, 5, 10, 11)
4. **RF4 Quick chat sends what it must not.** A message with an attachment, starting with "/" or "Claude,", or sent while Claude is working or within 5 minutes of its reply, never reaches Google; with no key, no consent or Quick chat off, nothing does. (Task 10)
5. **RF5 Undo loosens a gate, or a helper breaks a promise.** Undo never raises `assistant.permissions`, `computer.level`, `blockedApps` or any trust grant, and an undone Claude-prompt routine asks again with the "Add it" card; focus mode never hides a permission prompt or a computer-control question; the briefing runs at most once a day and never after its 90-minute window. (Tasks 3, 6)

---

### Task 1: Rules, and the encrypted secret store

**Files:**
- Modify: `F:\mini-hub\.superpowers\build-rules.md`, `implementer-contract.md`, `reviewer-contract.md` (git-ignored; the three places that say "never commit" or "no API key path"), `docs/03-security-and-permissions.md`, `docs/09-mini-bot-changes.md` (a section "Gemini for talking only", written as designed).
- Create: `runtime/lib/secrets.mjs`
- Modify: `runtime/lib/runtime.mjs` (build one `Secrets` for the data directory; nothing uses it yet)

**Interfaces:**
- Produces: `export class Secrets { constructor({ dir: string, protect?, unprotect? }); has(name): Promise<boolean>; get(name): Promise<string|null>; set(name, value: string): Promise<void>; remove(name): Promise<void> }`. Names are `gemini-key`, `calendar-link`, `voiceprint`; any other name throws. Files are `<dir>/secrets/<name>.bin`, written atomically. `protect`/`unprotect` default to Windows' per-user encryption.

- [ ] **Step 1: Amend the rules.** In the three contract files: builders still never touch git; the controller makes local commits only, never pushes; Gemini may do chat and voice only, with the key stored as in S1; no Playwright. In `docs/03` and `docs/09` add the short section naming exactly what reaches Google (Global Constraints).
- [ ] **Step 2: Implement `Secrets`.** Default protection is Windows DPAPI for the current user, called through `powershell.exe -NoProfile` with the data sent on standard input (never on a command line) and the result read from standard output. On the phone (`platform.phone`) every method throws "Not on the phone."
- [ ] **Step 3: Check by hand in a scratch script** (not committed): a round trip returns the same text; the file on disk does not contain the plain text; `get` of a missing name is `null`; a bad name throws.
- [ ] **Step 4: Run the checks** (tsc, compile, runtime suite). Expected: unchanged, all PASS, `compiled`.
- [ ] **Step 5: Review step (RF3).** Nothing logs a value; the data goes through stdin only.
- [ ] **Step 6: Controller commit:** `feat(0.9.2): encrypted secret store for the Gemini key, calendar link and voiceprint` (plugin repo), `docs: Gemini for talking only (rules, docs 03 and 09)` (hub repo, tracked files only).

### Task 2: The `voice` settings and the `gemini` trust

**Files:**
- Modify: `shared/config.mjs` (settings `version`, `defaultConfig`, `normalizeConfig`, `SETTINGS_KEYS`, `checkVoice`, `HOTKEY_LABELS`, `patchSettings`, `keepWhatACopyCannotHold`), `runtime/lib/trust.mjs`, `runtime/lib/runtime.mjs` (`TRUST_QUESTIONS`, `askTrust`, `dropTrust`), `hooks/lib/types.ts`, `hooks/lib/fields.ts`, `hooks/lib/config.ts` as needed to keep the copy in step.

**Interfaces:**
- Produces, in `config.voice`: `{ quickChat: false, headphones: false, voiceId: true, headsUpMinutes: 10, headsUpSay: false, briefing: { days: 'off' | 'daily' | 'weekdays', time: 'HH:MM' (default '08:00') }, briefingSay: false, focusMinutes: 25 }`; `config.hotkey.talkLive` (default `'off'`, the same rules as the other shortcuts); `TRUST_KINDS` gains `'gemini'`. Checks: booleans are on/off; `headsUpMinutes` an integer 0–60; `focusMinutes` an integer 1–240; `time` is `HH:MM` 24-hour; `days` one of the three words.
- `TRUST_QUESTIONS.gemini` (exact): `Let <name> talk to you through Google's Gemini? While Talk live is on, what you say is streamed to Google to answer you, and while Quick chat is on, what you type goes to Gemini first. On Google's free tier, Google may use it to improve its products. Claude's answers, your to-dos, calendar and voiceprint never go to Google. Nothing is sent while both are off. You can turn it off any time.` Answers: "Turn it on" / "Not now".

- [ ] **Step 1: Settings.** Add the `voice` group and `hotkey.talkLive` with their checks; raise the settings `version` by one; raise the runtime's `VERSION` to 10 (comment line `// 10: Gemini and the helpers.`) so the new Claude tools' version gate works from Task 3 on; old files read as the new version with defaults; extend `keepWhatACopyCannotHold` so an older session's copy cannot erase `voice` or `talkLive`.
- [ ] **Step 2: Trust.** Add `gemini` to `TRUST_KINDS` and the persisted file; `askTrust('gemini')` puts up the card above (only the owner's click in the bot answers it); `dropTrust('gemini')` needs nothing and, in the runtime, ends any live state (Task 10 reads it). A trust drop of `gemini` also forces `voice.quickChat` to behave as off until trust returns (the setting is kept).
- [ ] **Step 3: Claude-side copy.** `hooks/lib` types and `fields.ts` know the new settings so `/mini-bot set voice.quickChat on` works and rejects bad values with the checks' sentences. No key, link or voiceprint field exists there.
- [ ] **Step 4: Update existing tests only where they pin the old settings version or the trust kinds.**
- [ ] **Step 5: Run the checks.** Expected: all PASS, `compiled`.
- [ ] **Step 6: Controller commit:** `feat(0.9.2): voice settings and the Gemini consent`.

### Task 3: Undo (S5.1)

**Files:**
- Create: `runtime/lib/undo.mjs`
- Modify: `runtime/lib/runtime.mjs` (journal at `change()`, routes), PC-only list.

**Interfaces:**
- Produces: `export class Undo { constructor({ file, now }); load(); record({ label: string, inverse: object, kind: string }): void; list(): { id, label, at }[]; pop(): { id, label, inverse } | null }` keeping at most 10, persisted atomically at `<dataDir>/undo.json`. Routes (authenticated, not overlay-only): `GET /v1/undo` → `{ items: [{ id, label }] }` (newest first); `POST /v1/undo` → `{ undone: label } | { refused: reason }` plus the new state.
- Consumes: `applyOp`, `setConfig`, `change` in `runtime.mjs`.

- [ ] **Step 1: Journal at the one place changes enter.** In `change(op)` (and in the routines routes `POST /v1/routines` and `POST /v1/routines/remove`, which do not pass through it, and later in the helpers' own stores), before applying, record a label and the inverse of the op for: `wear`, `switch-move`, `delete-move`/`delete-addon` (only if they can be restored from the stored copy), profile `update`/`create`/`select`/`rename`, and `settings` patches limited to harmless keys: `display`, `sound`, `status`, `voice.headsUpMinutes`, `voice.headsUpSay`, `voice.briefing`, `voice.briefingSay`, `voice.focusMinutes`, `startup`, `live`, `notifications`.
- [ ] **Step 2: The gates.** A patch that touches `assistant.permissions`, `assistant.session`, `computer.*`, `hotkey.*`, `voice.quickChat`, `voice.voiceId`, or any trust is **never recorded**, so it is not undoable; `POST /v1/undo` when the newest item cannot be undone says so in one sentence ("I can't undo changes to permissions, computer control or listening."). A recorded inverse is re-checked by the same `applyOp` checks when applied.
- [ ] **Step 3: Routine removals.** The removal of a routine whose kind is `ask` records an inverse that does not re-add it: undo answers `{ refused: 'Add the routine again; I need your yes for that.' }` (and the entry is dropped). Removing a `say` routine is undoable. (RF5)
- [ ] **Step 4: Manual check in a practice run:** change the look (wear a hat), `POST /v1/undo` takes it off; ten changes then an eleventh drops the oldest; a permissions change is refused; the journal survives a runtime restart.
- [ ] **Step 5: Run the checks.** **Step 6: Review step (RF5).** **Step 7: Controller commit:** `feat(0.9.2): undo for Mini's own changes`.

### Task 4: To-do list (S5.3)

**Files:**
- Create: `runtime/lib/todos.mjs`
- Modify: `runtime/lib/runtime.mjs` (routes, state count, due reminders through the existing routines timer), PC-only list.

**Interfaces:**
- Produces: `export class Todos { constructor({ file, now }); load(); list(): Todo[]; add({ text, due?: ms }): Todo; done(id): Todo; remove(id): void; dueSoon(now): Todo[] }`, `Todo = { id, text, due: number|null, doneAt: number|null, createdAt }`; limits 200 items and 300 characters; text is plain (reject markup and control characters with a sentence naming the field). Routes: `GET /v1/todos`, `POST /v1/todos` (`{ text, due? }`; `due` is written like routines' times: `parseWhen` from `routines.mjs`), `POST /v1/todos/done`, `POST /v1/todos/remove`. State gains `todos: { open: number }` only. Each change is journaled for Task 3 (`add` ↔ remove, `done` ↔ reopen, `remove` ↔ add back).
- Consumes: `Routines.parseWhen`, `Undo.record`.

- [ ] **Step 1: Store and routes.** Stored at `<dataDir>/todos.json`, atomic writes.
- [ ] **Step 2: Due items.** An open item with a due time becomes a "say" announcement at that time (the existing `announcement` path), once; items overdue by more than 15 minutes at start are not announced but stay listed.
- [ ] **Step 3: Manual check:** add, list, tick, remove, the 201st item and a 301-character text are refused with sentences; a due item announces once.
- [ ] **Step 4: Checks. Step 5: Controller commit:** `feat(0.9.2): to-do list`.

### Task 5: Calendar and the meeting heads-up (S5.4)

**Files:**
- Create: `runtime/lib/ical.mjs` (the parser), `runtime/lib/calendar.mjs` (link, fetching, today's events, heads-up timing)
- Modify: `runtime/lib/runtime.mjs` (routes, timer), PC-only list.

**Interfaces:**
- Produces: `parseIcal(text: string, { from: ms, to: ms, zone?: string }): Event[]` where `Event = { id, title, start: ms, end: ms, allDay: boolean, location?: string, joinUrl?: string }`; it handles single and all-day events, `TZID` and UTC times, `RRULE` with `FREQ` daily/weekly (`BYDAY`)/monthly, `INTERVAL`, `COUNT`, `UNTIL`, `EXDATE`, and cancelled events (`STATUS:CANCELLED`) dropped. `joinUrl` is the first `https://` link on a Meet, Zoom or Teams host found in the location or description; nothing else is a join link. `class Calendar { constructor({ secrets, now, fetch }); linked(): Promise<boolean>; setLink(url): Promise<void>; removeLink(); today(): Promise<Event[]>; due(): Event[] }`. Routes: `GET /v1/calendar` → `{ linked, events }` (today only; **never** the link), `POST /v1/calendar/link` and `POST /v1/calendar/link/remove` (**overlay-only**).
- State gains `calendar: { linked: boolean }`. A heads-up is a card made with `cards.ask` (kind `'heads-up'`, with `{ title, minutes, joinUrl? }`, options **Join** (only when `joinUrl` exists) and **Dismiss**, waiting 10 minutes) that the overlay shows (Task 9); `Join` opens the link only on the owner's click.

- [ ] **Step 1: Parser.** No new dependency. Times are interpreted in the PC's time zone unless the event names one.
- [ ] **Step 2: Fetch and link.** Fetch `https` only, 15 s timeout, 2 MB cap, every 15 minutes and when the link is set; a failure is one quiet line in the Helpers page's status ("Couldn't read your calendar"), never the link and never an error body. `setLink` accepts `https://` addresses of at most 2000 characters; stored with `Secrets` as `calendar-link`.
- [ ] **Step 3: Heads-up timing.** `headsUpMinutes` before each timed event, once per event instance; none for all-day events; none while the PC was off at that time.
- [ ] **Step 4: Untrusted text.** Event titles and descriptions are other people's words: the Claude tool (Task 8) wraps them in the untrusted line from `hooks/lib/hub.ts`; the runtime never gives them to Gemini.
- [ ] **Step 5: Manual check** with a scratch `.ics` file served from a throwaway local server (not committed): a daily repeat, a weekly Mon/Thu repeat with one `EXDATE`, an all-day event, a Zoom link in the description, a time-zoned event; `GET /v1/calendar` shows today's list and no link anywhere in `/v1/state`, `/v1/calendar` or logs. (RF3)
- [ ] **Step 6: Checks. Step 7: Controller commit:** `feat(0.9.2): calendar and meeting heads-up`.

### Task 6: Focus mode and the morning briefing (S5.5, S5.6)

**Files:**
- Create: `runtime/lib/focus.mjs`, `runtime/lib/briefing.mjs`
- Modify: `runtime/lib/runtime.mjs` (routes, timers, state), PC-only list.

**Interfaces:**
- Produces: `class Focus { start({ minutes?: number }): { until: ms|null }; stop(); snapshot(): { on: boolean, until: ms|null } }` (`minutes` 1–240, omitted = `voice.focusMinutes`, `0` = until stopped); routes `POST /v1/focus/start`, `POST /v1/focus/stop`; state `focus: { on, until }`; it clears itself on restart (never restored). `class Briefing { constructor({ now, config, todos, calendar, sensors? }); due(): Card|null }` builds the card **locally from a template**: date, today's events, open to-dos due today or overdue, then battery and free disk **as the overlay reports them** (the runtime does not read sensors: the card carries placeholders that the overlay fills from its own readings, so readings still never reach the runtime or any tool).
- Rules: while focus is on, the runtime holds idle reactions, notices, `announcement`s, "say" speech, heads-up cards, the briefing and to-do due reminders; it **never** holds a card that asks the owner to decide something (permission prompts, computer-control questions, trust cards). Ending focus releases one line, "N things were held", and shows any heads-up still ahead of now.
- The briefing runs on `voice.briefing.days` at `time`, at most once per calendar day (remembered in `<dataDir>/briefing.json`), only within 90 minutes after `time`, and not while focus is on (it waits until focus ends if still inside the window).

- [ ] **Step 1: Focus.** Journal start/stop for Undo. **Step 2: Briefing.** One card, no model, nothing sent anywhere; spoken only if `briefingSay` and `live.speak` allow it.
- [ ] **Step 3: Manual check:** with a fake clock via the existing `now` injection in a scratch script: a briefing at 08:00 runs once; at 09:31 it is skipped; focus holds a say-routine but not a trust card (RF5); focus does not survive a restart.
- [ ] **Step 4: Checks. Step 5: Review step (RF5). Step 6: Controller commit:** `feat(0.9.2): focus mode and morning briefing`.

### Task 7: Honest results (S5.2)

**Files:**
- Create: `hooks/lib/outcome.ts`
- Modify: `hooks/lib/computer.ts`, `hooks/lib/hub.ts`, `hooks/lib/assistant.ts` (Mini's own tool answers), `runtime/lib/keeper.mjs` (`instructions`), `runtime/lib/activity.mjs`, `runtime/lib/runtime.mjs` (`POST /v1/activity` accepts `outcome`), `hooks/lib/bridge.ts` (`toolFinished`).

**Interfaces:**
- Produces: `type Outcome = 'done' | 'not checked' | 'failed' | 'waiting for you' | 'refused'`; `withStatus(outcome: Outcome, body: string): ToolAnswer` which puts exactly `Status: <outcome>` on the first line. Activity gains `outcome: Outcome | null` (the last Mini tool's), shown by the overlay in Task 9 only for `failed` and `waiting for you`. `withStatus` records the outcome in a module variable that `toolFinished` in `bridge.ts` reports in `POST /v1/activity` and then clears.
- Rules: apply to every Mini tool answer on the PC (computer, screen, page, routines, designs, hub, and the new helper tools); the phone's tools are left alone. `done` only when the thing was confirmed (a ticket finished, a route returned success); `not checked` when it ran but no confirmation came back; `waiting for you` when a card is open; `refused` for a gate or permission refusal.
- The session instructions (`instructions` in `keeper.mjs`, which are written once and are the owner's to edit afterwards) gain: "A tool answer starts with `Status:`. Never report anything better than the status says: 'waiting for you' is not done, 'not checked' is not confirmed." Existing instruction files are not rewritten; the same sentence is also added to the answer text of the first status line in a session ("Status lines: ...") so older instructions still see it.

- [ ] **Step 1: Implement and apply `withStatus`.** **Step 2: Activity and bridge.** **Step 3: Update existing tests that pin tool answer text, minimally.** **Step 4: Checks.**
- [ ] **Step 5: Controller commit:** `feat(0.9.2): honest results on every Mini tool answer`.

### Task 8: The helpers as Claude tools

**Files:**
- Create: `hooks/lib/helpers.ts`
- Modify: `hooks/register.ts` (register on the PC, main session only; `tool.call` branch), `hooks/lib/computer.ts` if a shared constant is needed (`MIN_HELPERS_VERSION = 10`), `README.md` section.

**Interfaces:**
- Produces: `HELPER_TOOLS` (name, description, inputSchema) and `serveHelper($, tool, input, signal): Promise<ToolAnswer>` for: `todo_add { text, when? }`, `todo_list {}`, `todo_done { id }`, `calendar_today {}`, `focus_start { minutes? }`, `focus_stop {}`, `mini_undo {}`. Answers use `withStatus`. `calendar_today` wraps event text in the untrusted line (`hooks/lib/hub.ts`). A subagent's call is denied with `MAIN_ONLY`; an older runtime (version < 10) answers "The Mini Bot running now is older and cannot do that. The person can run /mini-bot stop, then /mini-bot start."
- Consumes: the routes of Tasks 3–6, `connect`, `request` from `hooks/lib/client.ts`.

- [ ] **Step 1: Tools and wiring.** **Step 2: Check:** `tsc` and a practice run calling the tools' routes by `curl` (the mod itself is not run). **Step 3: Controller commit:** `feat(0.9.2): to-do, calendar, focus and undo tools for Claude`.

### Task 9: The helpers in the bot (overlay)

**Files:**
- Create: `runtime/overlay/TodoWindow.cs`
- Modify: `runtime/overlay/App.cs` (`MenuItems`: **Undo "<label>"**, **To-do**, **Focus** submenu: 25 / 50 / 90 minutes / until I stop / Stop; poll `/v1/undo` only when the menu opens), `runtime/overlay/PanelWindow.cs` or `Bubble.cs` (the focus badge with time left; the outcome tag for `failed` / `waiting for you`; the `Gemini` / `Claude` label on a reply), `runtime/overlay/StatusLine.cs` as needed. Cards (`heads-up`, `briefing`) use the existing card panel.

**Interfaces:**
- Consumes: Tasks 3–7 routes and the state fields `todos`, `focus`, `calendar`, `activity.outcome`, `activity.preview.by`. The label and the tags are drawn only when those fields are present (Task 10 fills `preview.by`).
- Produces: the heads-up card (title, "starts in N minutes", **Join** when `joinUrl` exists, **Dismiss**); the briefing card (the template's lines, the overlay fills battery and free disk from `Sensors.cs`'s own readings; never posted back); the To-do window (add, tick, delete, due time as text; themed like Customize).

- [ ] **Step 1: Menu, window, badge, cards, labels.** The focus badge and tags are drawn next to, never over, the access badge and indicators. **Step 2: Join** opens the link with the default browser only from the card's own button.
- [ ] **Step 3: Compile check; a practice-bot screenshot** of the menu, the To-do window and a focus badge (practice windows only).
- [ ] **Step 4: Controller commit:** `feat(0.9.2): helper surfaces in the bot (undo, to-do, focus, heads-up, briefing)`.

### Task 10: Gemini in the runtime: key, chat, router, live routes (S1, S2)

**Files:**
- Create: `runtime/lib/gemini.mjs`, `runtime/lib/router.mjs`
- Modify: `runtime/lib/prompts.mjs` (`only: 'main'`), `runtime/lib/runtime.mjs` (routes, `POST /v1/prompts` routing, activity `by`), `runtime/lib/activity.mjs` (`preview.by`), PC-only list.

**Interfaces:**
- Produces in `gemini.mjs`: `createGemini({ secrets, fetch, baseUrl?: string, now })` → `{ hasKey(): Promise<boolean>; setKey(key): Promise<void>; removeKey(); check(): Promise<{ ok: boolean, chatModel?: string, liveModel?: string, message: string }>; chat({ messages, tools, system, signal }): Promise<{ text?: string, call?: { name: string, args: object } }>; liveToken(): Promise<{ kind: 'ephemeral'|'key', secret: string, model: string, expiresAt: number }> }`. `baseUrl` is overridable with `MINI_BOT_GEMINI_URL` for the scratch fake. Model names come from `check()` (the models the owner's key lists); it records them (names only) in `<dataDir>/gemini.json`; with no Live model it says "Your key can't do live voice." Read Google's current Live API and ephemeral-token documentation while building; do not rely on memory. If ephemeral tokens are not available to a free key, `liveToken` returns the key itself with `kind: 'key'` and the task's report says so.
- Produces in `router.mjs`: `createRouter({ gemini, prompts, activity, config, trust, isEnrolled, todos, calendar, focus, undo, routines, now })` where `isEnrolled: () => Promise<boolean>` is wired to `secrets.has('voiceprint')` → `{ typed({ text, attachments, source }): Promise<{ id } >; live({ speaker, tool, args, transcript }): Promise<{ result: string }> }`.
- Routes: `POST /v1/gemini/key` / `.../key/remove` / `POST /v1/gemini/check` (**overlay-only**; the key arrives in the body and is never echoed), `POST /v1/live/token` (**overlay-only**; refused unless `trust.gemini`), `POST /v1/live/turn` (**overlay-only**; `{ speaker: 'owner'|'other'|'unsure'|'none', tool, args, transcript }`), `POST /v1/live/end` (**overlay-only**). `GET /v1/state` gains `gemini: { keyPresent, chatModel, liveModel, checkedAt }` and no secret.
- `Prompts.enqueue({ ..., only?: 'main' })`: an item with `only: 'main'` is handed by `claim` only to a session of role `main`, whatever `target()` is; items without it behave exactly as today. With `config.assistant.session` off, an `only: 'main'` enqueue throws a 409 with "Switch on my Claude session so I can hand things over." and queues nothing.

- [ ] **Step 1: `Prompts.only`** as above. **Step 2: `gemini.mjs`** with the key stored only through `Secrets`; errors say "the key was refused" or "Gemini is not answering", never the key or the body.
- [ ] **Step 3: The typed router (S2).** Typed text goes to Gemini only when `voice.quickChat`, a key, `trust.gemini`, no attachment, not starting with "/" or "Claude,", and Claude is idle and more than 5 minutes past its last reply (or it starts with "Gemini,"). Gemini gets the short system instruction (it is Mini's voice for conversation; it answers small talk and general questions itself; it must use `ask_claude` for anything about the PC, phone, web, files, code or apps; it must never say it did something it did not do; when unsure it hands off) and the nine tools. `ask_claude` queues the **original typed text** with `only: 'main'`. Local tools run in the runtime; what `todo_list` and `calendar_today` return is **appended to the bubble by the runtime** and Gemini's tool result is only "shown to the person". Gemini's reply becomes `activity` `completed` with `preview.by = 'gemini'`; Claude's turns carry `by = 'claude'`. On a Gemini failure: one notice, and the text goes to Claude as today.
- [ ] **Step 4: The live route (S3, S4).** `POST /v1/live/turn` runs the same tools; when `isEnrolled()` is true (and `voice.voiceId` is on) and `speaker !== 'owner'`, `ask_claude` and every local tool return "Only the owner can ask me to do that." and do nothing. With no voiceprint, `speaker: 'none'` is allowed as today. The transcript sent to Claude is the one the overlay posted; the prompt `source` is `'voice'` so its reply is read by the local voice.
- [ ] **Step 5: Manual check with the scratch fake Gemini:** a small-talk message is answered by the fake and shown labelled; "open my files" makes the fake call `ask_claude` and the queue holds the original text with `only: 'main'`; with Quick chat off, no consent, no key, an attachment, "/x", "Claude, x", or Claude working, the fake receives nothing; a `speaker:'other'` live call is refused and queues nothing; the key does not appear in `/v1/state`, any response or the runtime's output. (RF1, RF3, RF4)
- [ ] **Step 6: Checks. Step 7: Review step (RF1, RF3, RF4). Step 8: Controller commit:** `feat(0.9.2): Gemini chat, the router and the live routes`.

### Task 11: Voice ID: engine, install, voiceprint store (S4)

**Files:**
- Modify: `runtime/speech/install.ps1` (an `-VoiceId` option: pinned URLs and SHA-256 for the sherpa-onnx Windows build and one speaker-embedding model of about 25–30 MB; a file that does not match is deleted; `-Check` reports it), the `/mini-bot speech install` handler in `hooks/lib/commands.ts` (an option to add voice ID).
- Create: `runtime/overlay/VoiceId.cs`, `runtime/lib/voiceprint.mjs`
- Modify: `runtime/lib/runtime.mjs` (routes), `runtime/overlay.ps1` only if a reference is needed.

**Interfaces:**
- Produces in `voiceprint.mjs`: `class Voiceprint { constructor({ secrets, now }); status(): Promise<{ enrolled, samples, learnedAt }>; print(): Promise<{ enrolment: number[][], adaptive: number[][] }|null>; enrol(samples: number[][]): Promise<void>; learn(embedding: number[]): Promise<boolean>; reset(): Promise<void>; forget(): Promise<void> }`; stored encrypted as `voiceprint` (JSON, base64). `learn` obeys: one per minute, cap 30 adaptive, rolling out the oldest adaptive only. Routes: `GET /v1/voiceid` → `{ installed, enrolled, samples, learnedAt }` (authenticated), `POST /v1/voiceid/print`, `POST /v1/voiceid/enrol` (5 embeddings), `POST /v1/voiceid/learn` (**overlay-only** each; the print is a POST because the overlay's `Api.Overlay` only posts), `POST /v1/voiceid/reset` and `POST /v1/voiceid/forget` (authenticated: lowering needs nothing). Nothing but counts and times is in `/v1/state`.
- Produces in `VoiceId.cs`: `public class VoiceId { bool Available; double[] Embed(byte[] pcm16k); Result Score(double[] embedding, Print print) }` where `Result` is `Owner` / `Other` / `Unsure` with the cosine score, using two thresholds kept in one place (`OwnerAbove`, `LearnAbove` > `OwnerAbove`). Audio shorter than about 1.5 seconds is `Unsure`.

- [ ] **Step 1: Spike (stop point).** Prove one way to get an embedding from 16 kHz audio inside the overlay: sherpa-onnx's C API by P/Invoke, or its command-line tool, under `Add-Type`. Run it on a scratch recording made by **a built-in tone/silence file**, not a real microphone, to prove it loads and returns a vector of the model's size. If neither works, **stop and report** (what failed and the choices); do not continue the task.
- [ ] **Step 2: Installer and pinning.** Download once, compute the hashes, pin them in `install.ps1`, and put the URLs, sizes and hashes in the task report for the owner to see. `-Check` works.
- [ ] **Step 3: Store and routes. Step 4: Thresholds** set to the model's usual operating points and named constants; the owner tunes them after enrolling.
- [ ] **Step 5: Manual check** in a practice run: enrol five made-up vectors by `curl` (the overlay key from the practice run), `learn` rate-limit and cap, `reset`, `forget`; the file on disk has no readable numbers. (RF3)
- [ ] **Step 6: Checks. Step 7: Controller commit:** `feat(0.9.2): voice ID engine and voiceprint store`.

### Task 12: Talk live in the overlay (S3)

**Files:**
- Create: `runtime/overlay/GeminiLive.cs` (the WebSocket session and message handling), `runtime/overlay/AudioOut.cs` (a `waveOut` player for 24 kHz 16-bit mono, with a queue that can be dropped)
- Modify: `runtime/overlay/App.cs` (the toggle, consent, indicator, tray text, timers, the voice ID gate), `runtime/overlay/LiveVoice.cs` (the gate on the old path; spoken "stop talking" ends Talk live), `runtime/overlay/Hotkey.cs` (the `talkLive` key), `runtime/lib/activity.mjs` / `POST /v1/voice` (a `live` flag so the existing red indicator and the permissions state show it), menu item **Talk live** in `MenuItems`.

**Interfaces:**
- Consumes: `POST /v1/live/token`, `/v1/live/turn`, `/v1/live/end`, `/v1/trust/ask` with `what: 'gemini'`, `POST /v1/voiceid/print`, `POST /v1/voiceid/learn`, `VoiceId`, `Recorder`, `state.trust.gemini`, `state.config.voice.headphones`.
- Produces: `GeminiLive { Start(token, model, headphones), Stop(reason), event Heard(text), event Failed(reason) }`, and the behaviour below.

- [ ] **Step 1: The toggle and consent.** Switching on without the `gemini` grant asks for it (the card in Task 2) and starts only after the owner's own click there. Every start begins off; nothing restores it.
- [ ] **Step 2: The microphone.** Talk live takes the microphone: the `WakeListener` is paused and any dictation ended while it is on, and they resume as before when it ends. Audio is the `Recorder`'s 16 kHz chunks; nothing is recorded to disk.
- [ ] **Step 3: The session.** Connect with the token over `ClientWebSocket` (TLS 1.2), send the setup (the model from the token response; audio responses; input and output transcription on; the nine tools declared with **`ask_claude` taking no arguments**; context window compression and session resumption on so a long talk continues), stream chunks, play output through `AudioOut`, drop the queue when Gemini reports an interruption, show both transcripts in the bubble as they arrive. A tool call is answered by `POST /v1/live/turn` with who spoke; its `result` goes back as the tool response and Gemini says one short line ("On it, I've passed that to Claude."). Gemini is told only "Claude finished" or "Claude failed" afterwards, never Claude's words.
- [ ] **Step 4: Half-duplex.** Unless "I use headphones" is on, no microphone audio is sent while `AudioOut` or the Windows voice (`System.Speech`) is speaking, and a short tail after.
- [ ] **Step 5: Who spoke.** Each stretch of speech is scored by `VoiceId` as it is captured (when a voiceprint exists and `voice.voiceId` is on), the result held for the turn and posted with a tool call; a confident owner score adds a sample through `POST /v1/voiceid/learn`; the old "hey Mini" path asks the same question before anything goes to Claude and answers a stranger "Only the owner can ask me to do that." (RF1)
- [ ] **Step 6: Indicators and endings.** The existing red microphone indicator and a distinct live ring show for as long as audio flows, hidden or not (the indicator code is not moved); the tray text says it. It ends at once on: the companion stopping, the overlay exiting, the PC locking or sleeping, `gemini` trust dropped, the owner's toggle or spoken "stop talking" / "switch off the mic", a Gemini error or quota end, the network down for more than 5 seconds, 10 minutes with nobody speaking (a notice says why). Ending posts `/v1/live/end` and releases the microphone. (RF2)
- [ ] **Step 7: Compile check.** The full manual walk is the owner's (no microphone in a builder's run). **Step 8: Review step (RF1, RF2):** walk every send path and every ending in the code.
- [ ] **Step 9: Controller commit:** `feat(0.9.2): Talk live, real-time talk with Gemini`.

### Task 13: The Voice and Helpers pages in Customize

**Files:**
- Create: `runtime/overlay/VoicePage.cs`, `runtime/overlay/HelpersPage.cs`
- Modify: `runtime/overlay/CustomizeWindow.cs` (`TabNames` gains **Voice** and **Helpers**; each page is hosted without growing the file by more than the hosting code).

**Interfaces:**
- **Voice** page: Gemini key (a password-style box, **Check**, **Remove**, a link to Google AI Studio; the key is posted once to `POST /v1/gemini/key` and the box is cleared), Check's result (the models found, or "Your key can't do live voice"), **Quick chat by Gemini** (turning it on asks the consent first), **I use headphones**, **Talk live key**, **Voice ID** (on/off, **Learn my voice**: five short sentences shown one at a time, each recorded and embedded locally then posted to `/v1/voiceid/enrol` (recording needs the existing `mic` grant, asked through the existing consent, and shows the existing red indicator while each sentence records; no audio is kept once the embedding is made); **Reset to my first recording**; **Forget my voice**; when it last learned), the honest limits text from S4, and the **What goes where** text from S6 (exact words in the spec).
- **Helpers** page: calendar link (password-style box, posted once to `/v1/calendar/link`, **Remove**), heads-up minutes and say-aloud, briefing days/time/say-aloud, default focus minutes.

- [ ] **Step 1: Build both pages in the Claude look. Step 2: Compile check; practice-bot screenshots of the pages** (no key typed). **Step 3: Review step (RF3):** the key and link boxes are cleared after sending and never read back from the runtime.
- [ ] **Step 4: Controller commit:** `feat(0.9.2): Voice and Helpers pages`.

### Task 14: Docs, version, the whole-build review, the report

**Files:**
- Modify: `.claude-plugin/plugin.json` (`0.9.2`), `runtime/lib/runtime.mjs` (verify `VERSION = 10` and its comment, set in Task 2), `README.md`, `docs/09-mini-bot-changes.md`, `docs/03`, `docs/10` (a one-line entry), the later plans (`2026-11-23-phone-control.md`, `home-and-alexa.md`, `finishing.md`): runtime numbers move by one (this job's 10; Phase 5's 10 → 11, Phase 6's 11 → 12) and the sentence "on top of 0.9.1" becomes "on top of 0.9.2".
- Create: `docs/superpowers/reports/2026-12-05-gemini-voice-and-helpers.md` (what was built, the owner's checklist below, decisions taken, the sherpa-onnx and model choices with hashes, the Gemini models found at build time when known, what is not verified).

- [ ] **Step 1: Versions and docs.** **Step 2: Run every check** in Global Constraints; all PASS, `compiled`. **Step 3: A fresh whole-build reviewer** reads the spec, this plan and the diff of the job's commits, with RF1–RF5 and the owner's rules; fix what is real. **Step 4: The owner's checklist** in the report: put the key in Voice, Check; turn Quick chat on (consent); small talk answered by Gemini and a real request answered by Claude; switch Talk live on, talk, interrupt, switch off, see the indicator throughout; Learn my voice; have someone else ask for something real (refused, chat still works); undo a look; to-do; calendar link and a heads-up with Join; morning briefing; focus; honest statuses.
- [ ] **Step 5: Controller commit:** `feat(0.9.2): Gemini voice and six helpers (plugin 0.9.2, runtime 10)`; then the later-plan renumbering as `docs: move later phases up one runtime number` in the hub repo. Never push.
